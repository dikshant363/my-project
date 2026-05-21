package com.nexusfiles.app.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    /**
     * Emits null while the DataStore is loading (shows a loading spinner),
     * then "onboarding" or "home" once preferences are read.
     */
    val startDestination = prefsRepository.userPreferences
        .map { if (it.onboardingComplete) "home" else "onboarding" }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null, // null = loading; NavHost not shown yet
        )
}
