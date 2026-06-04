package com.nexusfiles.app

import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.ui.search.SearchViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(testDispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun makeFile(name: String, category: String = "Images") =
        uniffi.nexus_core.ClassifiedFile(
            path = "/sdcard/$name",
            name = name,
            extension = name.substringAfterLast('.', ""),
            sizeBytes = 1024uL,
            modifiedMs = 0L,
            category = category,
            subcategory = null,
            suggestedFolder = category,
            suggestedName = name,
            confidence = 0.9f,
            reason = "test",
        )

    private fun modelRepo(embeddingsReady: Boolean = false): ModelRepository =
        mockk<ModelRepository>().also {
            every { it.isEmbeddingsReady() } returns embeddingsReady
        }

    @Test
    fun `ScanResultHolder has 5 files — all returned when query is blank`() = runTest {
        val files = List(5) { makeFile("file$it.jpg") }
        val holder = fakeScanResultHolder().apply { this.files = files }
        val repository: NexusCoreRepository = mockk()
        // searchFiles not called for blank query
        coEvery { repository.searchFiles(any(), any(), any()) } coAnswers { emptyList() }

        val viewModel = SearchViewModel(repository, holder, modelRepo())
        advanceUntilIdle()

        assertEquals(5, viewModel.results.value.size)
    }

    @Test
    fun `setQuery('photo') — searchFiles called with that query`() = runTest {
        val files = List(5) { makeFile("file$it.jpg") }
        val photoFiles = listOf(makeFile("photo_001.jpg"))
        val holder = fakeScanResultHolder().apply { this.files = files }
        val repository: NexusCoreRepository = mockk()
        // Register specific matcher LAST so MockK checks it first.
        coEvery { repository.searchFiles(any(), any(), any()) } coAnswers { emptyList() }
        coEvery { repository.searchFiles(any(), eq("photo"), isNull()) } coAnswers { photoFiles }

        val viewModel = SearchViewModel(repository, holder, modelRepo())
        advanceUntilIdle()

        viewModel.setQuery("photo")
        advanceUntilIdle()

        val results = viewModel.results.value
        assertTrue("Expected photo results, got $results", results.isNotEmpty())
        assertEquals("photo_001.jpg", results.first().name)
    }

    @Test
    fun `setCategoryFilter filters by category`() = runTest {
        val files = listOf(
            makeFile("doc.pdf", "Documents"),
            makeFile("img.jpg", "Images"),
        )
        val docFiles = listOf(files[0])
        val holder = fakeScanResultHolder().apply { this.files = files }
        val repository: NexusCoreRepository = mockk()
        // Register specific matcher LAST so MockK checks it first.
        coEvery { repository.searchFiles(any(), any(), any()) } coAnswers { emptyList() }
        coEvery { repository.searchFiles(any(), eq(""), eq("Documents")) } coAnswers { docFiles }

        val viewModel = SearchViewModel(repository, holder, modelRepo())
        advanceUntilIdle()

        viewModel.setCategoryFilter("Documents")
        advanceUntilIdle()

        val results = viewModel.results.value
        assertEquals(1, results.size)
        assertEquals("doc.pdf", results.first().name)
    }
}
