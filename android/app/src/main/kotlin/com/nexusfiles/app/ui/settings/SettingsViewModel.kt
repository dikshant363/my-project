package com.nexusfiles.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.UserPreferences
import com.nexusfiles.app.data.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Theme preference exposed to the UI. */
enum class ThemeSetting { Light, System, Dark }

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefsRepo: UserPreferencesRepository,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = prefsRepo.userPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences(),
        )

    /** Update the dark-mode preference. [System] maps to no override (dark = false). */
    fun setTheme(theme: ThemeSetting) {
        viewModelScope.launch {
            prefsRepo.setDarkMode(theme == ThemeSetting.Dark)
        }
    }

    /** Update the AI trust level preference (0=Observer, 1=Assistant, 2=Autopilot). */
    fun setAiTrustLevel(level: Int) {
        viewModelScope.launch {
            prefsRepo.setAiTrustLevel(level)
        }
    }

    /** Pause or resume background knowledge-graph building. */
    fun setKgBuildingPaused(paused: Boolean) {
        viewModelScope.launch {
            prefsRepo.setKgBuildingPaused(paused)
        }
    }

    /** Clear onboarding state (used by "Clear app data" confirmation). */
    fun clearAppData() {
        viewModelScope.launch {
            // Phase 1: only clears onboarding state. Full wipe is Phase 3.
            prefsRepo.setOnboardingComplete()
        }
    }
}
