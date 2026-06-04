package com.nexusfiles.app

import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.UserPreferences
import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.ui.home.HomeUiState
import com.nexusfiles.app.ui.home.HomeViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [HomeViewModel].
 *
 * These tests run on the JVM only. [NexusCoreRepository] is mocked via MockK,
 * so the native nexus_core library is never loaded.
 *
 * The [mainDispatcher] parameter of [HomeViewModel] is injected with a
 * [StandardTestDispatcher] sharing the test scope's [testScheduler], so that
 * [advanceUntilIdle] fully drains all coroutines kicked off by [scan].
 *
 * MockK suspend mocks use [coEvery] with a non-suspending answer lambda to
 * avoid any internal dispatcher interactions that could prevent the test
 * scheduler from draining the work.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private fun fakePrefsRepository(): UserPreferencesRepository {
        val r = mockk<UserPreferencesRepository>(relaxed = true)
        every { r.userPreferences } returns flowOf(UserPreferences())
        coEvery { r.setLastScanTimestampMs(any()) } returns Unit
        return r
    }

    @Test
    fun `initial state is Idle`() = runTest {
        val viewModel = HomeViewModel(
            repository = mockk(),
            scanResultHolder = fakeScanResultHolder(),
            prefsRepository = fakePrefsRepository(),
            mainDispatcher = StandardTestDispatcher(testScheduler),
        )
        assertTrue(viewModel.uiState.value is HomeUiState.Idle)
    }

    @Test
    fun `scan transitions to HasData with 3 files`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository: NexusCoreRepository = mockk()
        val viewModel = HomeViewModel(repository, fakeScanResultHolder(), fakePrefsRepository(), dispatcher)

        val fakeFiles = List(3) { i ->
            uniffi.nexus_core.ClassifiedFile(
                path = "/sdcard/file$i.jpg",
                name = "file$i.jpg",
                extension = "jpg",
                sizeBytes = 1024uL,
                modifiedMs = 0L,
                category = "Images",
                subcategory = "Photo",
                suggestedFolder = "Images/Photos",
                suggestedName = "File $i",
                confidence = 0.9f,
                reason = "extension match"
            )
        }
        // Use a non-suspending answers block to avoid MockK dispatching internally.
        coEvery { repository.scanAndClassify(any()) } coAnswers { Result.success(fakeFiles) }
        coEvery { repository.getTrustStats() } coAnswers { Result.failure(Exception("stub")) }

        viewModel.scan(root = "/test/root")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected HasData, got $state", state is HomeUiState.HasData)
        assertEquals(3, (state as HomeUiState.HasData).files.size)
    }

    @Test
    fun `scan error transitions to Error state with message`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repository: NexusCoreRepository = mockk()
        val viewModel = HomeViewModel(repository, fakeScanResultHolder(), fakePrefsRepository(), dispatcher)

        coEvery { repository.scanAndClassify(any()) } coAnswers {
            Result.failure(Exception("Permission denied"))
        }
        coEvery { repository.getTrustStats() } coAnswers { Result.failure(Exception("stub")) }

        viewModel.scan(root = "/test/root")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Error, got $state", state is HomeUiState.Error)
        assertTrue((state as HomeUiState.Error).message.contains("Permission"))
    }
}
