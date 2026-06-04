package com.nexusfiles.app.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ClassifiedFileDtoTest {

    private val sample = uniffi.nexus_core.ClassifiedFile(
        path = "/storage/emulated/0/Documents/sample.pdf",
        name = "sample.pdf",
        extension = "pdf",
        sizeBytes = 12_345UL,
        modifiedMs = 1_727_000_000_000L,
        category = "Documents",
        subcategory = null,
        suggestedFolder = "Documents",
        suggestedName = "sample.pdf",
        confidence = 0.93f,
        reason = "extension match",
    )

    @Test
    fun `fromUniffi then toUniffi yields equal values`() {
        val roundTripped = ClassifiedFileDto.fromUniffi(sample).toUniffi()
        assertEquals(sample.path, roundTripped.path)
        assertEquals(sample.name, roundTripped.name)
        assertEquals(sample.extension, roundTripped.extension)
        assertEquals(sample.sizeBytes, roundTripped.sizeBytes)
        assertEquals(sample.modifiedMs, roundTripped.modifiedMs)
        assertEquals(sample.category, roundTripped.category)
        assertEquals(sample.subcategory, roundTripped.subcategory)
        assertEquals(sample.suggestedFolder, roundTripped.suggestedFolder)
        assertEquals(sample.suggestedName, roundTripped.suggestedName)
        assertEquals(sample.confidence, roundTripped.confidence, 0.0001f)
        assertEquals(sample.reason, roundTripped.reason)
    }

    @Test
    fun `json round-trip of envelope preserves all fields`() {
        val json = Json { encodeDefaults = true }
        val envelope = ScanCacheEnvelope(
            version = SCAN_CACHE_SCHEMA_VERSION,
            savedAtMs = 1_727_000_000_000L,
            files = listOf(ClassifiedFileDto.fromUniffi(sample)),
        )
        val payload = json.encodeToString(ScanCacheEnvelope.serializer(), envelope)
        val decoded = json.decodeFromString(ScanCacheEnvelope.serializer(), payload)
        assertEquals(envelope.version, decoded.version)
        assertEquals(envelope.savedAtMs, decoded.savedAtMs)
        assertEquals(1, decoded.files.size)
        assertEquals(envelope.files[0], decoded.files[0])
    }

    @Test
    fun `nullable extension survives round-trip`() {
        val noExt = sample.copy(extension = null, subcategory = "Finance")
        val dto = ClassifiedFileDto.fromUniffi(noExt)
        assertNotNull(dto)
        val back = dto.toUniffi()
        assertEquals(null, back.extension)
        assertEquals("Finance", back.subcategory)
    }
}
