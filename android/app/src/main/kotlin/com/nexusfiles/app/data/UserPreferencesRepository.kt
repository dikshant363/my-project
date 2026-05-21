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

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    val darkMode: Boolean = false,
    val aiTrustLevel: Int = 0,          // 0=L0 Observer, 1=L1 Assistant, 2=L2 Autopilot
    val kgBuildingPaused: Boolean = false,
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val AI_TRUST_LEVEL = intPreferencesKey("ai_trust_level")
        val KG_BUILDING_PAUSED = booleanPreferencesKey("kg_building_paused")
    }

    val userPreferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            aiTrustLevel = prefs[Keys.AI_TRUST_LEVEL] ?: 0,
            kgBuildingPaused = prefs[Keys.KG_BUILDING_PAUSED] ?: false,
        )
    }

    suspend fun setOnboardingComplete() {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = true }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setAiTrustLevel(level: Int) {
        context.dataStore.edit { it[Keys.AI_TRUST_LEVEL] = level }
    }

    suspend fun setKgBuildingPaused(paused: Boolean) {
        context.dataStore.edit { it[Keys.KG_BUILDING_PAUSED] = paused }
    }
}
