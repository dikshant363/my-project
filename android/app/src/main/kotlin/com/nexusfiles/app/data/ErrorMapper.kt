package com.nexusfiles.app.data

import uniffi.nexus_core.NexusException

/**
 * Maps raw [Throwable] values (typically [NexusException] subclasses thrown across
 * the Rust FFI boundary) to short, user-readable sentences.
 *
 * Rules:
 * - Never expose errno codes, Rust module paths, or stack traces.
 * - Every message ends with a period.
 * - Actionable messages hint at what the user can do.
 */
object ErrorMapper {

    fun toUserMessage(e: Throwable): String = when (e) {
        is NexusException.Io -> mapIoMessage(e.message ?: "")
        is NexusException.ScanFailed -> "Scan failed — try granting storage access and scanning again."
        is NexusException.HistoryDbException -> "Couldn't save this action. Your files were not moved."
        is NexusException.ActionNotFound -> "This action has already been undone or doesn't exist."
        is NexusException.UndoFailed -> "Undo failed — the file may have been moved elsewhere."
        is NexusException.VaultAuthenticationRequired -> "Vault is locked. Enter your passphrase to continue."
        is NexusException.VaultDecryptionFailed -> "Incorrect passphrase. Please try again."
        is NexusException.VaultCryptoFailed -> "Encryption error — the file was not sealed."
        is NexusException.VaultItemNotFound -> "Vault item not found — it may have already been removed."
        is NexusException.VaultDbException -> "Vault database error. Your files are safe."
        is NexusException.ModelNotLoaded -> "AI model isn't loaded yet. Set up AI features first."
        is NexusException.EmbeddingFailed -> "Couldn't index this file for search."
        is NexusException.LlmException -> "AI response failed — try again."
        else -> "Something went wrong. Your files were not changed."
    }

    /**
     * Interprets the OS error message embedded in [NexusException.Io].
     * Rust formats these as "Permission denied (os error 13)" or
     * "No such file or directory (os error 2)" etc.
     */
    private fun mapIoMessage(raw: String): String = when {
        raw.contains("Permission denied", ignoreCase = true) ||
        raw.contains("os error 13", ignoreCase = true) ->
            "Storage permission required. Grant \"All files access\" in Settings → Storage."

        raw.contains("No such file or directory", ignoreCase = true) ||
        raw.contains("os error 2", ignoreCase = true) ->
            "File not found — it may have been moved or deleted outside this app."

        raw.contains("Invalid cross-device link", ignoreCase = true) ||
        raw.contains("os error 18", ignoreCase = true) ->
            "Couldn't move file across storage areas. Try copying instead."

        raw.contains("No space left", ignoreCase = true) ||
        raw.contains("os error 28", ignoreCase = true) ->
            "Not enough storage space to complete this action."

        raw.contains("Read-only file system", ignoreCase = true) ||
        raw.contains("os error 30", ignoreCase = true) ->
            "Storage is read-only. Check that no USB debugging mount is active."

        else -> "File operation failed. Your files were not changed."
    }
}
