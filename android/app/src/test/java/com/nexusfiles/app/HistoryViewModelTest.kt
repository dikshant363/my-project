package com.nexusfiles.app

import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.ui.history.HistoryUiState
import com.nexusfiles.app.ui.history.HistoryViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeEntry(index: Int) = uniffi.nexus_core.HistoryEntry(
        actionId = "action-$index",
        actionType = "move",
        srcPath = "/sdcard/src_$index.jpg",
        dstPath = "/sdcard/dst_$index.jpg",
        timestampMs = System.currentTimeMillis() - index * 60_000L,
        undone = false,
    )

    @Test
    fun `getHistory returns 3 entries — state is Loaded with 3 entries`() = runTest {
        val entries = List(3) { makeEntry(it) }
        val repository: NexusCoreRepository = mockk()
        coEvery { repository.getHistory() } coAnswers { Result.success(entries) }

        val viewModel = HistoryViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Loaded, got $state", state is HistoryUiState.Loaded)
        assertEquals(3, (state as HistoryUiState.Loaded).entries.size)
    }

    @Test
    fun `undoAction — repository undoAction called with correct id`() = runTest {
        val entries = List(3) { makeEntry(it) }
        val repository: NexusCoreRepository = mockk()
        coEvery { repository.getHistory() } coAnswers { Result.success(entries) }
        coEvery { repository.undoAction(any()) } coAnswers { Result.success(Unit) }

        val viewModel = HistoryViewModel(repository)
        advanceUntilIdle()

        viewModel.undoAction("action-1")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.undoAction("action-1") }
    }

    @Test
    fun `undoAction marks entry as undone in state`() = runTest {
        val entries = List(3) { makeEntry(it) }
        val repository: NexusCoreRepository = mockk()
        coEvery { repository.getHistory() } coAnswers { Result.success(entries) }
        coEvery { repository.undoAction(any()) } coAnswers { Result.success(Unit) }

        val viewModel = HistoryViewModel(repository)
        advanceUntilIdle()

        viewModel.undoAction("action-0")
        advanceUntilIdle()

        val state = viewModel.uiState.value as HistoryUiState.Loaded
        val undoneEntry = state.entries.find { it.actionId == "action-0" }
        assertTrue("Entry should be marked undone", undoneEntry?.undone == true)
    }
}
