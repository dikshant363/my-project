package com.nexusfiles.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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

/**
 * Returns `true` if [category] (as returned by the Rust classifier) falls within this scope.
 *
 * Category strings are the lowercase names produced by [nexus_core::FileCategory]:
 * "Images", "Videos", "Audio", "Documents", "Archives", "Downloads", "Other", etc.
 */
fun ScanScope.includes(category: String): Boolean {
    return when (category.lowercase()) {
        "images"    -> includePhotos
        "videos"    -> includeVideos
        "documents",
        "spreadsheets",
        "presentations" -> includeDocuments
        "audio"     -> includeAudio
        "archives"  -> includeArchives
        "downloads" -> includeDownloads
        // Code, Other, and anything unrecognised respect the "Other" toggle.
        else        -> includeOther
    }
}

/**
 * Which file categories the AI Organize screen should suggest.
 *
 * Default on: Photos, Videos, Documents, Audio — the four categories that
 * users clearly own and want organised.
 * Default off: Archives, Downloads, Other — noisier categories with higher
 * false-positive risk; user can opt in via Settings → Scan Scope.
 */
data class ScanScope(
    val includePhotos: Boolean = true,
    val includeVideos: Boolean = true,
    val includeDocuments: Boolean = true,
    val includeAudio: Boolean = true,
    val includeArchives: Boolean = false,
    val includeDownloads: Boolean = false,
    val includeOther: Boolean = false,
)

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    /** 0 = Follow system, 1 = Always light, 2 = Always dark. */
    val themeSetting: Int = THEME_SYSTEM,
    val aiTrustLevel: Int = 0,          // 0=L0 Observer, 1=L1 Assistant, 2=L2 Autopilot
    val kgBuildingPaused: Boolean = false,
    /** True once the user has set a vault passphrase for the first time. */
    val vaultEnrolled: Boolean = false,
    /** True once the KG tutorial has been dismissed (so it only shows once). */
    val kgTutorialSeen: Boolean = false,
    /**
     * Base64-encoded PBKDF2 check value stored at vault enrollment time.
     * Used to validate the passphrase before accepting an unlock attempt.
     */
    val vaultPassphraseCheckValue: String? = null,
    /** Base64-encoded random salt used to derive [vaultPassphraseCheckValue]. */
    val vaultPassphraseSalt: String? = null,
    /** Which file categories to surface in AI Organize suggestions. */
    val scanScope: ScanScope = ScanScope(),
    /** Epoch milliseconds of the last completed scan; 0L = never scanned. */
    val lastScanTimestampMs: Long = 0L,
) {
    /** Backward-compat helper — true when themeSetting == THEME_DARK. */
    val darkMode: Boolean get() = themeSetting == THEME_DARK
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ONBOARDING_COMPLETE         = booleanPreferencesKey("onboarding_complete")
        // Replaces the old boolean DARK_MODE key with a 3-way int.
        val THEME_SETTING               = intPreferencesKey("theme_setting")
        val AI_TRUST_LEVEL              = intPreferencesKey("ai_trust_level")
        val KG_BUILDING_PAUSED          = booleanPreferencesKey("kg_building_paused")
        val VAULT_ENROLLED              = booleanPreferencesKey("vault_enrolled")
        val KG_TUTORIAL_SEEN            = booleanPreferencesKey("kg_tutorial_seen")
        val VAULT_PASSPHRASE_CHECK      = stringPreferencesKey("vault_passphrase_check")
        val VAULT_PASSPHRASE_SALT       = stringPreferencesKey("vault_passphrase_salt")
        // Scan scope — each category is a separate boolean (easy to extend)
        val SCOPE_PHOTOS                = booleanPreferencesKey("scope_photos")
        val SCOPE_VIDEOS                = booleanPreferencesKey("scope_videos")
        val SCOPE_DOCUMENTS             = booleanPreferencesKey("scope_documents")
        val SCOPE_AUDIO                 = booleanPreferencesKey("scope_audio")
        val SCOPE_ARCHIVES              = booleanPreferencesKey("scope_archives")
        val SCOPE_DOWNLOADS             = booleanPreferencesKey("scope_downloads")
        val SCOPE_OTHER                 = booleanPreferencesKey("scope_other")
        val LAST_SCAN_TIMESTAMP_MS      = longPreferencesKey("last_scan_timestamp_ms")
    }

    val userPreferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            onboardingComplete        = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            themeSetting              = prefs[Keys.THEME_SETTING] ?: THEME_SYSTEM,
            aiTrustLevel              = prefs[Keys.AI_TRUST_LEVEL] ?: 0,
            kgBuildingPaused          = prefs[Keys.KG_BUILDING_PAUSED] ?: false,
            vaultEnrolled             = prefs[Keys.VAULT_ENROLLED] ?: false,
            kgTutorialSeen            = prefs[Keys.KG_TUTORIAL_SEEN] ?: false,
            vaultPassphraseCheckValue = prefs[Keys.VAULT_PASSPHRASE_CHECK],
            vaultPassphraseSalt       = prefs[Keys.VAULT_PASSPHRASE_SALT],
            scanScope = ScanScope(
                includePhotos     = prefs[Keys.SCOPE_PHOTOS]     ?: true,
                includeVideos     = prefs[Keys.SCOPE_VIDEOS]     ?: true,
                includeDocuments  = prefs[Keys.SCOPE_DOCUMENTS]  ?: true,
                includeAudio      = prefs[Keys.SCOPE_AUDIO]      ?: true,
                includeArchives   = prefs[Keys.SCOPE_ARCHIVES]   ?: false,
                includeDownloads  = prefs[Keys.SCOPE_DOWNLOADS]  ?: false,
                includeOther      = prefs[Keys.SCOPE_OTHER]      ?: false,
            ),
            lastScanTimestampMs = prefs[Keys.LAST_SCAN_TIMESTAMP_MS] ?: 0L,
        )
    }

    /** Stamp the current epoch ms as the most recent scan time. */
    suspend fun setLastScanTimestampMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SCAN_TIMESTAMP_MS] = timestampMs }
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

    suspend fun setKgTutorialSeen(seen: Boolean) {
        context.dataStore.edit { it[Keys.KG_TUTORIAL_SEEN] = seen }
    }

    /** Store the PBKDF2 check value and its salt for passphrase validation. */
    suspend fun setVaultPassphraseCheck(checkValue: String, salt: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VAULT_PASSPHRASE_CHECK] = checkValue
            prefs[Keys.VAULT_PASSPHRASE_SALT]  = salt
        }
    }

    /** Persist a full [ScanScope] update. Only changed keys are written. */
    suspend fun setScanScope(scope: ScanScope) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SCOPE_PHOTOS]    = scope.includePhotos
            prefs[Keys.SCOPE_VIDEOS]    = scope.includeVideos
            prefs[Keys.SCOPE_DOCUMENTS] = scope.includeDocuments
            prefs[Keys.SCOPE_AUDIO]     = scope.includeAudio
            prefs[Keys.SCOPE_ARCHIVES]  = scope.includeArchives
            prefs[Keys.SCOPE_DOWNLOADS] = scope.includeDownloads
            prefs[Keys.SCOPE_OTHER]     = scope.includeOther
        }
    }
}
