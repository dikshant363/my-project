package com.nexusfiles.app

import com.nexusfiles.app.data.UserPreferencesRepository
import com.nexusfiles.app.ui.onboarding.OnboardingViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: OnboardingViewModel
    private val prefsRepository: UserPreferencesRepository = mockk()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = OnboardingViewModel(prefsRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `completeOnboarding calls setOnboardingComplete and invokes callback`() = runTest {
        coEvery { prefsRepository.setOnboardingComplete() } returns Unit
        var callbackInvoked = false

        viewModel.completeOnboarding { callbackInvoked = true }
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { prefsRepository.setOnboardingComplete() }
        assert(callbackInvoked) { "onDone callback should have been called" }
    }
}
