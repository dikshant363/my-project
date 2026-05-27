package com.nexusfiles.app.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    prefsRepository: UserPreferencesRepository,
    modelRepository: ModelRepository,
) : ViewModel() {

    /**
     * Determines the first screen shown on launch:
     * - `model_extraction` if bundled models have not yet been copied to private storage
     * - `onboarding`       if this is the first run (no onboarding completed)
     * - `home`             for returning users with models extracted
     *
     * Emits null while the DataStore is loading (shows a spinner).
     */
    val startDestination = prefsRepository.userPreferences
        .map { prefs ->
            when {
                !modelRepository.areAllBundledModelsExtracted() -> "model_extraction"
                !prefs.onboardingComplete -> "onboarding"
                else -> "home"
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )
}
