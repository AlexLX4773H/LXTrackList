package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class Par04PriorityUiTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `updatePriority updates state and saves into MediaEntry`() = runBlocking {
        var insertedEntry: MediaEntry? = null
        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "insert" -> {
                    insertedEntry = args!![0] as MediaEntry
                    1L
                }
                "getAllEntriesByUser", "getAllEntries" -> emptyFlow<List<MediaEntry>>()
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    List::class.java -> emptyList<Any>()
                    kotlinx.coroutines.flow.Flow::class.java -> emptyFlow<Any>()
                    else -> null
                }
            }
        } as MediaEntryDao

        val repo = MediaRepository(dao = dao, userProfileDao = null)
        val vm = AddEditViewModel(repository = repo, entryId = null, initialMediaType = MediaType.ANIME)
        vm.updateTitle("Priority Test Anime")
        vm.updateStatus(MediaStatus.PLAN_TO_WATCH)
        assertEquals(Priority.MEDIUM, vm.uiState.value.priority)

        vm.updatePriority(Priority.HIGH)
        assertEquals(Priority.HIGH, vm.uiState.value.priority)

        vm.saveEntry()
        assertTrue(vm.uiState.value.isSaved)
        assertEquals(Priority.HIGH, insertedEntry?.priority)
    }

    @Test
    fun `AddEditScreen and DetailScreen wire Priority LXChip row and badge`() {
        val addEditFile = listOf(
            File("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt"),
            File("app/src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        ).first { it.exists() }.readText()
        assertTrue(addEditFile.contains("Priority.entries.forEach"))
        assertTrue(addEditFile.contains("LXChip("))
        assertTrue(addEditFile.contains("viewModel.updatePriority(priority)"))

        val detailFile = listOf(
            File("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt"),
            File("app/src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
        ).first { it.exists() }.readText()
        assertTrue(detailFile.contains("Priority: \${entry.priority.displayName}"))
    }
}
