package com.nexusfiles.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ScanScope
import com.nexusfiles.app.data.StoragePermissionHelper
import com.nexusfiles.app.data.THEME_DARK
import com.nexusfiles.app.data.THEME_LIGHT
import com.nexusfiles.app.data.THEME_SYSTEM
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
    val storagePermissionHelper: StoragePermissionHelper,
) : ViewModel() {

    fun hasFullFileAccess(): Boolean = storagePermissionHelper.hasFullFileAccess()

    fun fullFileAccessIntent(context: android.content.Context) =
        storagePermissionHelper.fullFileAccessIntent(context)

    val preferences: StateFlow<UserPreferences> = prefsRepo.userPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences(),
        )

    /** Persist a 3-way theme choice (Light / System / Dark). */
    fun setTheme(theme: ThemeSetting) {
        viewModelScope.launch {
            prefsRepo.setThemeSetting(
                when (theme) {
                    ThemeSetting.Light  -> THEME_LIGHT
                    ThemeSetting.System -> THEME_SYSTEM
                    ThemeSetting.Dark   -> THEME_DARK
                }
            )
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

    /** Persist an updated [ScanScope]. Takes effect on the next Suggestions load. */
    fun setScanScope(scope: ScanScope) {
        viewModelScope.launch {
            prefsRepo.setScanScope(scope)
        }
    }

    /** Wipe all user preferences (theme, trust level, onboarding state). Files are untouched. */
    fun clearAppData() {
        viewModelScope.launch {
            prefsRepo.clearAll()
        }
    }
}
