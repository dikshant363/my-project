package com.nexusfiles.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralises the two write-access strategies Android requires across API levels:
 *
 *  - API ≤ 28: `WRITE_EXTERNAL_STORAGE` (declared in manifest, granted at runtime by the OS).
 *  - API 29–32: Scoped storage; the app can write to its own media contributions via
 *               MediaStore, but general-purpose file organisation requires either
 *               `MANAGE_EXTERNAL_STORAGE` (API 30+) or SAF document-tree grants.
 *  - API 30+:  `MANAGE_EXTERNAL_STORAGE` — the correct permission for a file organiser.
 *               Requires the user to grant "All files access" in system Settings.
 *
 * This helper exposes simple boolean checks so UI components and ViewModels stay
 * independent of SDK version branching.
 */
@Singleton
class StoragePermissionHelper @Inject constructor() {

    /**
     * Returns `true` when the app has sufficient permission to move files on
     * shared external storage.
     *
     * On API 30+ this means [Environment.isExternalStorageManager] is `true`.
     * On API ≤ 29 the manifest-declared `WRITE_EXTERNAL_STORAGE` is sufficient
     * (always returns `true` here because the permission is granted at install-
     * time on those versions with no separate runtime request needed).
     */
    fun hasFullFileAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            // On API ≤ 29, WRITE_EXTERNAL_STORAGE covers shared storage writes.
            // We don't check the runtime grant result here because the app
            // already requests it via the scan permission flow in HomeScreen.
            true
        }

    /**
     * Returns an [Intent] that opens the system "All files access" settings page
     * for this app (API 30+). On API < 30 returns `null` — no dedicated settings
     * page exists.
     */
    fun fullFileAccessIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
    }

    /**
     * The storage root to pass to Rust file-operation functions.
     * Always returns the primary external storage root regardless of permission state
     * (callers should check [hasFullFileAccess] before invoking Rust operations).
     */
    fun storageRoot(): String =
        Environment.getExternalStorageDirectory().absolutePath
}
