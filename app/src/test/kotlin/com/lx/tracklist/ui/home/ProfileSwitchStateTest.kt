package com.lx.tracklist.ui.home

import com.lx.tracklist.data.local.CustomCategoryDao
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.local.SubCategoryDao
import com.lx.tracklist.data.local.UserProfileDao
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.ui.navigation.shouldHideContentForProfileSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileSwitchStateTest {

    private fun defaultDaoReturn(returnType: Class<*>): Any? = when (returnType) {
        Boolean::class.javaPrimitiveType -> false
        Int::class.javaPrimitiveType -> 0
        Long::class.javaPrimitiveType -> 0L
        List::class.java -> emptyList<Any>()
        Flow::class.java -> flowOf(emptyList<Any>())
        else -> null
    }

    private fun multiUserRepository(
        profiles: List<UserProfile>,
        entriesByUser: Map<Long, List<MediaEntry>>,
        queryDelayMs: Long = 20L
    ): MediaRepository {
        val entryDao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllEntriesByUser" -> {
                    val userId = args[0] as Long
                    flow {
                        delay(queryDelayMs)
                        emit(entriesByUser[userId].orEmpty())
                    }
                }
                "sanitizeZeroUserIds" -> Unit
                else -> defaultDaoReturn(method.returnType)
            }
        } as MediaEntryDao

        val profileDao = Proxy.newProxyInstance(
            UserProfileDao::class.java.classLoader,
            arrayOf(UserProfileDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getCount" -> profiles.size
                "getProfileById" -> {
                    val id = args[0] as Long
                    profiles.firstOrNull { it.id == id }
                }
                "getAllProfilesSync" -> profiles
                "getAllProfiles" -> flowOf(profiles)
                else -> defaultDaoReturn(method.returnType)
            }
        } as UserProfileDao

        val customDao = Proxy.newProxyInstance(
            CustomCategoryDao::class.java.classLoader,
            arrayOf(CustomCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllCategories" -> {
                    val userId = args[0] as Long
                    flowOf(
                        listOf(
                            CustomCategory(
                                id = userId * 10,
                                userId = userId,
                                name = "Cat-$userId",
                                mediaType = MediaType.ANIME
                            )
                        )
                    )
                }
                else -> defaultDaoReturn(method.returnType)
            }
        } as CustomCategoryDao

        val subDao = Proxy.newProxyInstance(
            SubCategoryDao::class.java.classLoader,
            arrayOf(SubCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllSubCategories" -> {
                    val userId = args[0] as Long
                    flowOf(
                        listOf(
                            SubCategory(
                                id = userId * 100,
                                userId = userId,
                                categoryKey = MediaType.ANIME.name,
                                name = "Sub-$userId"
                            )
                        )
                    )
                }
                else -> defaultDaoReturn(method.returnType)
            }
        } as SubCategoryDao

        return MediaRepository(
            dao = entryDao,
            userProfileDao = profileDao,
            customCategoryDao = customDao,
            subCategoryDao = subDao
        )
    }

    @Test
    fun `activeUserMediaSnapshot never mixes target userId with previous profile entries`() = runTest {
        val profile1 = UserProfile(id = 1L, name = "Main", isDefault = true)
        val profile2 = UserProfile(id = 2L, name = "LX MLX", passKey = "1234")
        val p1Entry = MediaEntry(id = 11L, userId = 1L, title = "Public Show", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
        val p2Entry = MediaEntry(id = 22L, userId = 2L, title = "Secret Locked Show", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)

        val repo = multiUserRepository(
            profiles = listOf(profile1, profile2),
            entriesByUser = mapOf(1L to listOf(p1Entry), 2L to listOf(p2Entry)),
            queryDelayMs = 25L
        )
        repo.isUserInitialized.first { it }

        val firstSnapshot = repo.activeUserMediaSnapshot().first()
        assertEquals(1L, firstSnapshot.userId)
        assertEquals(listOf(p1Entry), firstSnapshot.entries)

        repo.switchUser(profile2)
        val secondSnapshot = repo.activeUserMediaSnapshot().first { it.userId == 2L }
        assertEquals(listOf(p2Entry), secondSnapshot.entries)
        assertTrue(secondSnapshot.entries.all { it.userId == 2L })
        assertTrue(secondSnapshot.customCategories.all { it.userId == 2L })
        assertTrue(secondSnapshot.subCategories.all { it.userId == 2L })

        repo.switchUser(profile1)
        val thirdSnapshot = repo.activeUserMediaSnapshot().first { it.userId == 1L }
        assertEquals(listOf(p1Entry), thirdSnapshot.entries)
        assertTrue(thirdSnapshot.entries.none { it.userId == 2L })
    }

    @Test
    fun `HomeViewModel keeps isSwitchingUser true until target profile snapshot settles`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val profile1 = UserProfile(id = 1L, name = "Main", isDefault = true)
            val profile2 = UserProfile(id = 2L, name = "LX MLX", passKey = "1234")
            val p1Entry = MediaEntry(id = 11L, userId = 1L, title = "Public Show", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
            val p2Entry = MediaEntry(id = 22L, userId = 2L, title = "Secret Locked Show", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)

            val repo = multiUserRepository(
                profiles = listOf(profile1, profile2),
                entriesByUser = mapOf(1L to listOf(p1Entry), 2L to listOf(p2Entry)),
                queryDelayMs = 40L
            )
            repo.isUserInitialized.first { it }
            repo.switchUser(profile2)

            val vm = HomeViewModel(repo)
            val observedStates = mutableListOf<HomeUiState>()
            val collectorJob = launch(dispatcher) {
                vm.uiState.collect { observedStates.add(it) }
            }

            advanceUntilIdle()
            val settledLocked = vm.uiState.value
            assertEquals(2L, settledLocked.activeUser.id)
            assertEquals(2L, settledLocked.entriesUserId)
            assertFalse(settledLocked.isSwitchingUser)
            assertEquals(listOf(p2Entry), settledLocked.allUserEntries)

            // Switch from locked profile 2 -> profile 1
            vm.switchUser(profile1)
            // Advance just one turn to collect the synchronous switch-start state
            testScheduler.runCurrent()

            // Switch is still in progress: must still report isSwitchingUser = true
            assertTrue(vm.uiState.value.isSwitchingUser)

            // Wait for Room delayed flow + combine to finish
            advanceUntilIdle()

            val settledPublic = vm.uiState.value
            assertFalse(settledPublic.isSwitchingUser)
            assertEquals(1L, settledPublic.activeUser.id)
            assertEquals(1L, settledPublic.entriesUserId)
            assertEquals(listOf(p1Entry), settledPublic.allUserEntries)

            // No emitted state may ever advertise profile 1 while holding profile 2's entries
            val leakedStates = observedStates.filter {
                !it.isSwitchingUser && it.activeUser.id == 1L && it.allUserEntries.any { e -> e.userId == 2L }
            }
            assertTrue("Expected zero states with leaked locked-account entries, got $leakedStates", leakedStates.isEmpty())

            collectorJob.cancel()
            advanceUntilIdle()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `isHomeProfileSwitchPending and shouldHideContentForProfileSwitch guard all transition states`() {
        assertTrue(
            isHomeProfileSwitchPending(
                activeUserId = 2L,
                snapshotUserId = 2L,
                targetUserId = 1L,
                isSwitchInFlight = true,
                isCreatingUser = false
            )
        )
        assertTrue(
            isHomeProfileSwitchPending(
                activeUserId = 1L,
                snapshotUserId = 2L,
                targetUserId = 1L,
                isSwitchInFlight = false,
                isCreatingUser = false
            )
        )
        assertFalse(
            isHomeProfileSwitchPending(
                activeUserId = 1L,
                snapshotUserId = 1L,
                targetUserId = 1L,
                isSwitchInFlight = false,
                isCreatingUser = false
            )
        )

        assertTrue(
            shouldHideContentForProfileSwitch(
                isUserInitialized = false,
                isViewModelSwitching = false,
                pendingSwitchUserId = null,
                pendingCreateUser = false,
                activeUserId = 1L,
                entriesUserId = 1L
            )
        )
        assertTrue(
            shouldHideContentForProfileSwitch(
                isUserInitialized = true,
                isViewModelSwitching = false,
                pendingSwitchUserId = 1L,
                pendingCreateUser = false,
                activeUserId = 2L,
                entriesUserId = 2L
            )
        )
        assertTrue(
            shouldHideContentForProfileSwitch(
                isUserInitialized = true,
                isViewModelSwitching = false,
                pendingSwitchUserId = null,
                pendingCreateUser = false,
                activeUserId = 1L,
                entriesUserId = 2L
            )
        )
        assertFalse(
            shouldHideContentForProfileSwitch(
                isUserInitialized = true,
                isViewModelSwitching = false,
                pendingSwitchUserId = null,
                pendingCreateUser = false,
                activeUserId = 1L,
                entriesUserId = 1L
            )
        )
    }
}
