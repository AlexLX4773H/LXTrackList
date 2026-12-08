package com.lx.tracklist.data.remote

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Regression tests for JOB-16 foreground service & cancel-notification lifecycle:
 * - Canceling all jobs when only Music is running posts exactly one "Music Sync canceled" notification.
 * - Idle jobs (e.g. TachiyomiResolverManager) do not post cancel notifications when canceled while idle.
 * - Stopping SyncForegroundService when no instance is active does not invoke startService(ACTION_STOP).
 */
class Job16ForegroundServiceLifecycleTest {

    private class RecordingContext : ContextWrapper(null) {
        val startServiceActions = mutableListOf<String?>()

        override fun getApplicationContext(): Context = this

        override fun startService(service: Intent?): ComponentName? {
            startServiceActions.add(service?.action)
            return null
        }

        override fun startForegroundService(service: Intent?): ComponentName? {
            startServiceActions.add(service?.action)
            return null
        }
    }

    @Before
    fun setUp() {
        NotificationHelper.onCompleteNotificationForTest = null
        resetManagerStates()
    }

    @After
    fun tearDown() {
        NotificationHelper.onCompleteNotificationForTest = null
        resetManagerStates()
    }

    private fun resetManagerStates() {
        setStateFlow(MusicSyncManager, "_syncState", MusicSyncProgress(isRunning = false))
        setStateFlow(JikanSyncManager, "_syncState", JikanSyncProgress(isRunning = false))
        setStateFlow(TmdbSyncManager, "_syncState", TmdbSyncProgress(isRunning = false))
        setStateFlow(BookSyncManager, "_syncState", BookSyncProgress(isRunning = false))
        setStateFlow(GameSyncManager, "_syncState", GameSyncProgress(isRunning = false))
        setStateFlow(TachiyomiResolverManager, "_resolveState", TachiyomiResolveProgress(isRunning = false))
        resetCancelFlag(MusicSyncManager)
        resetCancelFlag(TachiyomiResolverManager)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> setStateFlow(target: Any, fieldName: String, value: T) {
        val f: Field = target.javaClass.getDeclaredField(fieldName)
        f.isAccessible = true
        (f.get(target) as MutableStateFlow<T>).value = value
    }

    private fun resetCancelFlag(target: Any) {
        val f: Field = target.javaClass.getDeclaredField("cancelNotified")
        f.isAccessible = true
        (f.get(target) as AtomicBoolean).set(false)
    }

    @Test
    fun cancelAllWhenOnlyMusicIsRunningPostsExactlyOneMusicCancelNotification() {
        val dispatched = mutableListOf<Pair<String, Boolean>>()
        NotificationHelper.onCompleteNotificationForTest = { title, isCancelled ->
            dispatched.add(title to isCancelled)
        }

        setStateFlow(
            MusicSyncManager,
            "_syncState",
            MusicSyncProgress(
                isRunning = true,
                profileId = 1L,
                profileName = null,
                completedCount = 2,
                totalCount = 5
            )
        )

        val recordingContext = RecordingContext()
        SyncForegroundService.cancelAllSyncs(recordingContext)

        assertEquals(listOf("Music Sync canceled" to true), dispatched)
        assertFalse(MusicSyncManager.syncState.value.isRunning)

        // Calling cancel again is idempotent and must not duplicate notifications
        MusicSyncManager.cancelSync(recordingContext)
        TachiyomiResolverManager.cancelResolution(recordingContext)
        assertEquals(1, dispatched.size)
        assertTrueOrEmpty(recordingContext.startServiceActions)
    }

    private fun assertTrueOrEmpty(actions: List<String?>) {
        assertEquals(emptyList<String?>(), actions)
    }

    @Test
    fun stopWhenNoForegroundInstanceIsActiveNeverStartsServiceJustToStopIt() {
        val recordingContext = RecordingContext()
        SyncForegroundService.stop(recordingContext)
        assertEquals(emptyList<String?>(), recordingContext.startServiceActions)
        assertNull(SyncForegroundService.serviceStartFailure.value)
    }

    /**
     * Android kills the app when a service started with startForegroundService stops before it
     * calls startForeground. A sync with nothing to do finishes inside that window, so stop()
     * must leave such a service to its own observer, which stops it once it is in the foreground.
     */
    @Test
    fun stopLeavesAServiceThatHasNotGoneForegroundYetRunning() {
        val starting = SyncForegroundService()
        setServiceStatic("activeInstance", starting)
        setServiceStatic("lastRequestedProfileName", "Main Profile")
        try {
            SyncForegroundService.stop(RecordingContext())
            assertEquals("Main Profile", getServiceStatic("lastRequestedProfileName"))
        } finally {
            setServiceStatic("activeInstance", null)
            setServiceStatic("lastRequestedProfileName", null)
        }
    }

    private fun serviceStatic(name: String): Field =
        SyncForegroundService::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun setServiceStatic(name: String, value: Any?) = serviceStatic(name).set(null, value)

    private fun getServiceStatic(name: String): Any? = serviceStatic(name).get(null)
}
