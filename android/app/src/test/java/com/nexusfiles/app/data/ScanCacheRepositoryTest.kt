package com.nexusfiles.app.data

import android.content.Context
import android.util.Log
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class ScanCacheRepositoryTest {

    private lateinit var tmpDir: File
    private lateinit var context: Context
    private lateinit var repo: ScanCacheRepository

    private fun sample(name: String): uniffi.nexus_core.ClassifiedFile =
        uniffi.nexus_core.ClassifiedFile(
            path = "/storage/emulated/0/$name",
            name = name,
            extension = "pdf",
            sizeBytes = 1_024UL,
            modifiedMs = 1_727_000_000_000L,
            category = "Documents",
            subcategory = null,
            suggestedFolder = "Documents",
            suggestedName = name,
            confidence = 0.91f,
            reason = "test",
        )

    @Before
    fun setUp() {
        // android.util.Log throws RuntimeException in JVM unit tests.
        mockkStatic(Log::class)
        every { Log.i(any(), any()) } returns 0
        every { Log.w(any(), any<Throwable>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>(), any()) } returns 0

        tmpDir = createTempDirectory("nexus-cache-test").toFile()
        context = mockk()
        every { context.filesDir } returns tmpDir
        repo = ScanCacheRepository(context)
    }

    @After
    fun tearDown() {
        tmpDir.deleteRecursively()
        unmockkStatic(Log::class)
    }

    @Test
    fun `load returns null when no cache file exists`() = runTest {
        assertNull(repo.load())
    }

    @Test
    fun `save then load round-trips the file list`() = runTest {
        val files = listOf(sample("a.pdf"), sample("b.pdf"))
        repo.save(files)
        val loaded = repo.load()
        assertNotNull(loaded)
        assertEquals(2, loaded!!.size)
        assertEquals("a.pdf", loaded[0].name)
        assertEquals("b.pdf", loaded[1].name)
    }

    @Test
    fun `load discards cache with wrong schema version`() = runTest {
        // Write a stale envelope with version 999.
        File(tmpDir, "scan_cache.json").writeText(
            """{"version":999,"savedAtMs":0,"files":[]}"""
        )
        assertNull(repo.load())
        // After discard, file should be gone.
        assertEquals(false, File(tmpDir, "scan_cache.json").exists())
    }

    @Test
    fun `load returns null on corrupt JSON and deletes the file`() = runTest {
        File(tmpDir, "scan_cache.json").writeText("not valid json {{")
        assertNull(repo.load())
        assertEquals(false, File(tmpDir, "scan_cache.json").exists())
    }

    @Test
    fun `clear removes the cache file`() = runTest {
        repo.save(listOf(sample("a.pdf")))
        assertEquals(true, File(tmpDir, "scan_cache.json").exists())
        repo.clear()
        assertEquals(false, File(tmpDir, "scan_cache.json").exists())
    }
}
