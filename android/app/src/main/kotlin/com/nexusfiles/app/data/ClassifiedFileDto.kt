package com.nexusfiles.app.data

import kotlinx.serialization.Serializable

/** Bump when the on-disk schema changes; old caches with a different version are discarded. */
const val SCAN_CACHE_SCHEMA_VERSION: Int = 1

/**
 * JSON-serializable mirror of `uniffi.nexus_core.ClassifiedFile`.
 *
 * UniFFI-generated types can't carry `@Serializable`, so we round-trip via this DTO.
 * Field names match the Kotlin side of the bridge.
 */
@Serializable
data class ClassifiedFileDto(
    val path: String,
    val name: String,
    val extension: String?,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val category: String,
    val subcategory: String?,
    val suggestedFolder: String,
    val suggestedName: String,
    val confidence: Float,
    val reason: String,
) {
    fun toUniffi(): uniffi.nexus_core.ClassifiedFile = uniffi.nexus_core.ClassifiedFile(
        path = path,
        name = name,
        extension = extension,
        sizeBytes = sizeBytes.toULong(),
        modifiedMs = modifiedMs,
        category = category,
        subcategory = subcategory,
        suggestedFolder = suggestedFolder,
        suggestedName = suggestedName,
        confidence = confidence,
        reason = reason,
    )

    companion object {
        fun fromUniffi(f: uniffi.nexus_core.ClassifiedFile): ClassifiedFileDto = ClassifiedFileDto(
            path = f.path,
            name = f.name,
            extension = f.extension,
            sizeBytes = f.sizeBytes.toLong(),
            modifiedMs = f.modifiedMs,
            category = f.category,
            subcategory = f.subcategory,
            suggestedFolder = f.suggestedFolder,
            suggestedName = f.suggestedName,
            confidence = f.confidence,
            reason = f.reason,
        )
    }
}

/** Versioned envelope so cache reads can detect and discard old schemas. */
@Serializable
data class ScanCacheEnvelope(
    val version: Int,
    val savedAtMs: Long,
    val files: List<ClassifiedFileDto>,
)
