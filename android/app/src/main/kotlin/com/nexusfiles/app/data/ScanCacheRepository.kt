package com.nexusfiles.app.data

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the most recent scan result to app-private storage so cold start
 * can restore the Home `HasData` state without re-scanning.
 *
 * Cache lives at `filesDir/scan_cache.json`. Writes are atomic (write-then-rename).
 * Reads tolerate missing/corrupt files and schema-version mismatches by returning null.
 */
@Singleton
class ScanCacheRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cacheFile: File by lazy { File(context.filesDir, "scan_cache.json") }
    private val tmpFile: File by lazy { File(context.filesDir, "scan_cache.json.tmp") }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Read the cached file list. Returns null on absent / corrupt / version mismatch. */
    suspend fun load(): List<uniffi.nexus_core.ClassifiedFile>? = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext null
        try {
            val raw = cacheFile.readText()
            val envelope = json.decodeFromString(ScanCacheEnvelope.serializer(), raw)
            if (envelope.version != SCAN_CACHE_SCHEMA_VERSION) {
                Log.i(TAG, "Cache version ${envelope.version} != $SCAN_CACHE_SCHEMA_VERSION, discarding")
                cacheFile.delete()
                return@withContext null
            }
            envelope.files.map { it.toUniffi() }
        } catch (e: SerializationException) {
            Log.w(TAG, "Cache parse failed, discarding", e)
            cacheFile.delete()
            null
        } catch (e: Exception) {
            Log.w(TAG, "Cache read failed", e)
            null
        }
    }

    /** Write [files] to cache atomically. Errors are logged but not thrown. */
    suspend fun save(files: List<uniffi.nexus_core.ClassifiedFile>) = withContext(Dispatchers.IO) {
        try {
            val envelope = ScanCacheEnvelope(
                version = SCAN_CACHE_SCHEMA_VERSION,
                savedAtMs = System.currentTimeMillis(),
                files = files.map { ClassifiedFileDto.fromUniffi(it) },
            )
            val payload = json.encodeToString(ScanCacheEnvelope.serializer(), envelope)
            tmpFile.writeText(payload)
            if (!tmpFile.renameTo(cacheFile)) {
                // Fallback: rename can fail on some filesystems; fall back to copy.
                cacheFile.writeText(payload)
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cache write failed", e)
        }
    }

    /** Delete the cache (used on app-data wipe). */
    suspend fun clear() = withContext(Dispatchers.IO) {
        cacheFile.delete()
        tmpFile.delete()
    }

    private companion object {
        const val TAG = "ScanCacheRepository"
    }
}
