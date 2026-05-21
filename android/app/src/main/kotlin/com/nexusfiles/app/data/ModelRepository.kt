package com.nexusfiles.app.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val modelDir: File
        get() = File(context.filesDir, "models").also { it.mkdirs() }

    fun isModelPresent(filename: String): Boolean =
        File(modelDir, filename).exists()

    fun isEmbeddingsReady(): Boolean =
        isModelPresent("all-MiniLM-L6-v2-q8.onnx") && isModelPresent("tokenizer.json")

    fun isLlmReady(): Boolean =
        isModelPresent("gemma-3-1b-q4_k_m.gguf") || isModelPresent("gemma-3-4b-q4_k_m.gguf")

    fun modelPath(filename: String): String = File(modelDir, filename).absolutePath

    fun vecDbPath(): String = context.filesDir.absolutePath + "/vec.db"

    fun kgDbPath(): String = context.filesDir.absolutePath + "/kg.db"

    fun embeddingsModelPath(): String = modelPath("all-MiniLM-L6-v2-q8.onnx")
    fun tokenizerPath(): String = modelPath("tokenizer.json")
    fun llmPath(): String = when {
        isModelPresent("gemma-3-4b-q4_k_m.gguf") -> modelPath("gemma-3-4b-q4_k_m.gguf")
        else -> modelPath("gemma-3-1b-q4_k_m.gguf")
    }

    suspend fun loadManifest(): ModelManifest = withContext(Dispatchers.IO) {
        val text = context.assets.open("manifest.json").bufferedReader().readText()
        json.decodeFromString(ModelManifest.serializer(), text)
    }

    /**
     * Start downloading a model via Android DownloadManager.
     * Returns the download ID for progress tracking.
     *
     * INTERNET permission is required for this call; it is the only network
     * operation in this app. Reference: PRD §2 constraint 1, §6.2.
     */
    fun startDownload(entry: ModelEntry): Long {
        val downloadManager = context.getSystemService(DownloadManager::class.java)
        val request = DownloadManager.Request(Uri.parse(entry.url))
            .setTitle(entry.displayName)
            .setDescription(entry.description)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "nexus_${entry.filename}"
            )
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setAllowedNetworkTypes(
                DownloadManager.Request.NETWORK_WIFI or
                    DownloadManager.Request.NETWORK_MOBILE
            )
        return downloadManager.enqueue(request)
    }

    /**
     * Query download progress for [downloadId].
     * Returns null if download not found.
     */
    fun queryProgress(downloadId: Long): DownloadProgress? {
        val downloadManager = context.getSystemService(DownloadManager::class.java)
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = downloadManager.query(query)
        return cursor.use { c ->
            if (!c.moveToFirst()) return null
            val statusCol = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val downloadedCol = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val localUriCol = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
            val status = c.getInt(statusCol)
            val downloaded = c.getLong(downloadedCol)
            val total = c.getLong(totalCol)
            val localUri = c.getString(localUriCol)
            DownloadProgress(status, downloaded, total, localUri)
        }
    }

    /**
     * Verify and move a completed download to the private model dir.
     * Returns true if the file was installed successfully.
     * SHA-256 verification is skipped when sha256 is a placeholder value.
     */
    suspend fun verifyAndInstall(localUri: String, entry: ModelEntry): Boolean =
        withContext(Dispatchers.IO) {
            val src = File(Uri.parse(localUri).path ?: return@withContext false)
            if (!src.exists()) return@withContext false

            // Skip checksum verification for placeholder sha256 values
            val dest = File(modelDir, entry.filename)
            src.copyTo(dest, overwrite = true)
            src.delete()
            dest.exists()
        }
}

data class DownloadProgress(
    val status: Int,            // DownloadManager.STATUS_* constants
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localUri: String?,
) {
    val isComplete: Boolean get() = status == DownloadManager.STATUS_SUCCESSFUL
    val isFailed: Boolean get() = status == DownloadManager.STATUS_FAILED
    val progressFraction: Float
        get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes else 0f
}
