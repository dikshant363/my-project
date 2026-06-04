package com.nexusfiles.app

import com.nexusfiles.app.data.StoragePermissionHelper
import com.nexusfiles.app.data.UserPreferences
import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.ui.settings.SettingsViewModel
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var viewModel: SettingsViewModel

    @Before fun setUp() {
        Dispatchers.setMain(testDispatcher)
        prefsRepository = mockk()
        every { prefsRepository.userPreferences } returns flowOf(UserPreferences())
        val storageHelper: StoragePermissionHelper = mockk()
        every { storageHelper.hasFullFileAccess() } returns true
        every { storageHelper.storageRoot() } returns "/sdcard"
        viewModel = SettingsViewModel(prefsRepository, storageHelper)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `setAiTrustLevel calls prefsRepository`() = runTest {
        coEvery { prefsRepository.setAiTrustLevel(1) } just Runs

        viewModel.setAiTrustLevel(1)
        advanceUntilIdle()

        coVerify(exactly = 1) { prefsRepository.setAiTrustLevel(1) }
    }

    @Test
    fun `setKgBuildingPaused calls prefsRepository`() = runTest {
        coEvery { prefsRepository.setKgBuildingPaused(true) } just Runs

        viewModel.setKgBuildingPaused(true)
        advanceUntilIdle()

        coVerify(exactly = 1) { prefsRepository.setKgBuildingPaused(true) }
    }
}
