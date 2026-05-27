package com.nexusfiles.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

/**
 * Theme preference: 0 = Follow system, 1 = Light, 2 = Dark.
 * Stored as an int so all three modes survive app restarts.
 */
const val THEME_SYSTEM = 0
const val THEME_LIGHT  = 1
const val THEME_DARK   = 2

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    /** 0 = Follow system, 1 = Always light, 2 = Always dark. */
    val themeSetting: Int = THEME_SYSTEM,
    val aiTrustLevel: Int = 0,          // 0=L0 Observer, 1=L1 Assistant, 2=L2 Autopilot
    val kgBuildingPaused: Boolean = false,
    /** True once the user has set a vault passphrase for the first time. */
    val vaultEnrolled: Boolean = false,
) {
    /** Backward-compat helper — true when themeSetting == THEME_DARK. */
    val darkMode: Boolean get() = themeSetting == THEME_DARK
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        // Replaces the old boolean DARK_MODE key with a 3-way int.
        val THEME_SETTING       = intPreferencesKey("theme_setting")
        val AI_TRUST_LEVEL      = intPreferencesKey("ai_trust_level")
        val KG_BUILDING_PAUSED  = booleanPreferencesKey("kg_building_paused")
        val VAULT_ENROLLED      = booleanPreferencesKey("vault_enrolled")
    }

    val userPreferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            themeSetting       = prefs[Keys.THEME_SETTING] ?: THEME_SYSTEM,
            aiTrustLevel       = prefs[Keys.AI_TRUST_LEVEL] ?: 0,
            kgBuildingPaused   = prefs[Keys.KG_BUILDING_PAUSED] ?: false,
            vaultEnrolled      = prefs[Keys.VAULT_ENROLLED] ?: false,
        )
    }

    suspend fun setOnboardingComplete() {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = true }
    }

    /** Reset all settings to defaults (does NOT delete files). */
    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun setThemeSetting(setting: Int) {
        context.dataStore.edit { it[Keys.THEME_SETTING] = setting.coerceIn(THEME_SYSTEM, THEME_DARK) }
    }

    suspend fun setAiTrustLevel(level: Int) {
        context.dataStore.edit { it[Keys.AI_TRUST_LEVEL] = level }
    }

    suspend fun setKgBuildingPaused(paused: Boolean) {
        context.dataStore.edit { it[Keys.KG_BUILDING_PAUSED] = paused }
    }

    suspend fun setVaultEnrolled(enrolled: Boolean) {
        context.dataStore.edit { it[Keys.VAULT_ENROLLED] = enrolled }
    }
}
