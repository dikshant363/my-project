package com.nexusfiles.app.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages AI model files in app-private storage.
 *
 * This build ships models pre-bundled in `assets/models/` so no download is
 * required. On first launch, [extractBundledModels] copies them to [modelDir]
 * (app-private storage) where the Rust core can read them via normal file I/O.
 *
 * Models bundled in this APK:
 *  - `all-MiniLM-L6-v2-q8.onnx` — sentence-transformer for semantic search
 *  - `tokenizer.json`             — tokenizer for the embedding model
 *  - `qwen2.5-1.5b-instruct-q4_k_m.gguf` — Qwen2.5 1.5B for Chat with Files
 */
@Singleton
class ModelRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val modelDir: File
        get() = File(context.filesDir, "models").also { it.mkdirs() }

    // ── Bundled model filenames ───────────────────────────────────────────────

    private val bundledModels = listOf(
        "all-MiniLM-L6-v2-q8.onnx",
        "tokenizer.json",
        "qwen2.5-1.5b-instruct-q4_k_m.gguf",
    )

    // ── Status helpers ────────────────────────────────────────────────────────

    fun isModelPresent(filename: String): Boolean =
        File(modelDir, filename).exists()

    fun isEmbeddingsReady(): Boolean =
        isModelPresent("all-MiniLM-L6-v2-q8.onnx") && isModelPresent("tokenizer.json")

    fun isLlmReady(): Boolean =
        isModelPresent("qwen2.5-1.5b-instruct-q4_k_m.gguf") ||
        isModelPresent("gemma-3-1b-q4_k_m.gguf") ||
        isModelPresent("gemma-3-4b-q4_k_m.gguf")

    fun areAllBundledModelsExtracted(): Boolean =
        bundledModels.all { isModelPresent(it) }

    fun modelPath(filename: String): String = File(modelDir, filename).absolutePath

    fun vecDbPath(): String = context.filesDir.absolutePath + "/vec.db"
    fun kgDbPath(): String = context.filesDir.absolutePath + "/kg.db"
    fun vaultDbPath(): String = context.filesDir.absolutePath + "/vault.db"
    fun vaultDir(): String = context.filesDir.absolutePath + "/vault"
    fun vaultTmpDir(): String = context.filesDir.absolutePath + "/vault_tmp"

    fun embeddingsModelPath(): String = modelPath("all-MiniLM-L6-v2-q8.onnx")
    fun tokenizerPath(): String = modelPath("tokenizer.json")

    fun llmPath(): String = when {
        isModelPresent("qwen2.5-1.5b-instruct-q4_k_m.gguf") ->
            modelPath("qwen2.5-1.5b-instruct-q4_k_m.gguf")
        isModelPresent("gemma-3-4b-q4_k_m.gguf") -> modelPath("gemma-3-4b-q4_k_m.gguf")
        else -> modelPath("gemma-3-1b-q4_k_m.gguf")
    }

    // ── Asset extraction ──────────────────────────────────────────────────────

    /**
     * Copy bundled models from `assets/models/` to app-private [modelDir].
     * Skips files that are already present (idempotent).
     *
     * Large models (~940 MB) take several seconds — call on a background thread
     * and show a progress UI.
     *
     * @return number of files actually copied (0 if all already present).
     */
    suspend fun extractBundledModels(
        onProgress: (filename: String, done: Int, total: Int) -> Unit = { _, _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        var copied = 0
        bundledModels.forEachIndexed { idx, filename ->
            val dest = File(modelDir, filename)
            if (!dest.exists()) {
                onProgress(filename, idx, bundledModels.size)
                Log.i("ModelRepository", "Extracting bundled model: $filename")
                try {
                    context.assets.open("models/$filename").use { input ->
                        dest.outputStream().use { output ->
                            input.copyTo(output, bufferSize = 1 shl 20) // 1 MB chunks
                        }
                    }
                    copied++
                    Log.i("ModelRepository", "Extracted $filename (${dest.length()} bytes)")
                } catch (e: Exception) {
                    Log.e("ModelRepository", "Failed to extract $filename: ${e.message}")
                    dest.delete() // clean up partial file
                }
            }
        }
        onProgress("done", bundledModels.size, bundledModels.size)
        copied
    }

    // ── Manifest + download (kept for future OTA model updates) ──────────────

    suspend fun loadManifest(): ModelManifest = withContext(Dispatchers.IO) {
        val text = context.assets.open("manifest.json").bufferedReader().readText()
        json.decodeFromString(ModelManifest.serializer(), text)
    }

    fun startDownload(entry: ModelEntry): Long {
        val downloadManager = context.getSystemService(DownloadManager::class.java)
        val request = DownloadManager.Request(Uri.parse(entry.url))
            .setTitle(entry.displayName)
            .setDescription(entry.description)
            .setDestinationInExternalFilesDir(
                context, Environment.DIRECTORY_DOWNLOADS, "nexus_${entry.filename}"
            )
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedNetworkTypes(
                DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
            )
        return downloadManager.enqueue(request)
    }

    fun queryProgress(downloadId: Long): DownloadProgress? {
        val dm = context.getSystemService(DownloadManager::class.java)
        val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
        return cursor.use { c ->
            if (!c.moveToFirst()) return null
            DownloadProgress(
                status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                bytesDownloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                totalBytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                localUri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)),
            )
        }
    }

    suspend fun verifyAndInstall(localUri: String, entry: ModelEntry): Boolean =
        withContext(Dispatchers.IO) {
            val src = File(Uri.parse(localUri).path ?: return@withContext false)
            if (!src.exists()) return@withContext false
            val dest = File(modelDir, entry.filename)
            src.copyTo(dest, overwrite = true)
            src.delete()
            dest.exists()
        }
}

data class DownloadProgress(
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localUri: String?,
) {
    val isComplete: Boolean get() = status == DownloadManager.STATUS_SUCCESSFUL
    val isFailed: Boolean get() = status == DownloadManager.STATUS_FAILED
    val progressFraction: Float
        get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else 0f
}
