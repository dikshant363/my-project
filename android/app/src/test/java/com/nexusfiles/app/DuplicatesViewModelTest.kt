package com.nexusfiles.app

import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.ui.duplicates.DuplicatesUiState
import com.nexusfiles.app.ui.duplicates.DuplicatesViewModel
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
class DuplicatesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val fakeGroup = uniffi.nexus_core.DuplicateGroup(
        filePaths = listOf("/sdcard/a.jpg", "/sdcard/b.jpg"),
        duplicateType = "exact",
        confidence = 1.0f,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `findDuplicates returns 1 group — state is Loaded with 1 group`() = runTest {
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.findDuplicates(any()) } coAnswers { Result.success(listOf(fakeGroup)) }

        val viewModel = DuplicatesViewModel(repository, holder)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Loaded, got $state", state is DuplicatesUiState.Loaded)
        assertEquals(1, (state as DuplicatesUiState.Loaded).groups.size)
    }

    @Test
    fun `trashFile — repository trashFile called with correct path`() = runTest {
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.findDuplicates(any()) } coAnswers { Result.success(listOf(fakeGroup)) }
        coEvery { repository.trashFile(any()) } coAnswers { Result.success("action-trash-001") }

        val viewModel = DuplicatesViewModel(repository, holder)
        advanceUntilIdle()

        viewModel.trashFile("/sdcard/b.jpg")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.trashFile("/sdcard/b.jpg") }
    }

    @Test
    fun `trashFile removes path from group — group with 1 remaining path disappears`() = runTest {
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.findDuplicates(any()) } coAnswers { Result.success(listOf(fakeGroup)) }
        coEvery { repository.trashFile(any()) } coAnswers { Result.success("action-trash-001") }

        val viewModel = DuplicatesViewModel(repository, holder)
        advanceUntilIdle()

        viewModel.trashFile("/sdcard/b.jpg")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Empty after removing all duplicates, got $state", state is DuplicatesUiState.Empty)
    }
}
