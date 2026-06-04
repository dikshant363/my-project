package com.nexusfiles.app

import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.data.StoragePermissionHelper
import com.nexusfiles.app.data.UserPreferences
import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.ui.suggestions.SuggestionsUiState
import com.nexusfiles.app.ui.suggestions.SuggestionsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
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
class SuggestionsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(testDispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun makePrefsRepository(aiTrustLevel: Int = 0): UserPreferencesRepository {
        val prefsRepo: UserPreferencesRepository = mockk()
        every { prefsRepo.userPreferences } returns flowOf(UserPreferences(aiTrustLevel = aiTrustLevel))
        return prefsRepo
    }

    private fun makeStoragePermissionHelper(): StoragePermissionHelper {
        val helper: StoragePermissionHelper = mockk()
        every { helper.hasFullFileAccess() } returns true
        every { helper.storageRoot() } returns "/sdcard"
        return helper
    }

    private fun makeSuggestion(index: Int) = uniffi.nexus_core.OrganizeSuggestion(
        filePath = "/sdcard/file$index.jpg",
        fileName = "file$index.jpg",
        suggestedFolder = "Images/Photos",
        suggestedName = "photo_$index.jpg",
        category = "Images",
        subcategory = "Photo",
        confidence = 0.9f,
        reason = "extension match",
    )

    @Test
    fun `getSuggestions returns 3 items — state is Loaded with 3 pending`() = runTest {
        val suggestions = List(3) { makeSuggestion(it) }
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.getSuggestions(any()) } coAnswers { suggestions }

        val viewModel = SuggestionsViewModel(repository, holder, makePrefsRepository(), makeStoragePermissionHelper())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Loaded, got $state", state is SuggestionsUiState.Loaded)
        assertEquals(3, (state as SuggestionsUiState.Loaded).pending.size)
    }

    @Test
    fun `approveSuggestion — applySuggestion called once and approvedIds has 1 entry`() = runTest {
        val suggestions = List(3) { makeSuggestion(it) }
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.getSuggestions(any()) } coAnswers { suggestions }
        coEvery { repository.applySuggestion(any()) } coAnswers { Result.success("action-001") }

        val viewModel = SuggestionsViewModel(repository, holder, makePrefsRepository(), makeStoragePermissionHelper())
        advanceUntilIdle()

        viewModel.approveSuggestion(suggestions[0])
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.applySuggestion(suggestions[0]) }

        val state = viewModel.uiState.value as SuggestionsUiState.Loaded
        assertEquals(1, state.approvedIds.size)
        assertTrue(state.approvedIds.contains(suggestions[0].filePath))
    }

    @Test
    fun `rejectSuggestion — rejectedIds has 1 entry, no repo call`() = runTest {
        val suggestions = List(3) { makeSuggestion(it) }
        val repository: NexusCoreRepository = mockk()
        val holder = fakeScanResultHolder()

        coEvery { repository.getSuggestions(any()) } coAnswers { suggestions }

        val viewModel = SuggestionsViewModel(repository, holder, makePrefsRepository(), makeStoragePermissionHelper())
        advanceUntilIdle()

        viewModel.rejectSuggestion(suggestions[1])
        advanceUntilIdle()

        val state = viewModel.uiState.value as SuggestionsUiState.Loaded
        assertEquals(1, state.rejectedIds.size)
        coVerify(exactly = 0) { repository.applySuggestion(any()) }
    }
}
