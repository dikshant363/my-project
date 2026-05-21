package com.nexusfiles.app

import com.nexusfiles.app.data.ModelEntry
import com.nexusfiles.app.data.ModelManifest
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.ui.modelsetup.ModelSetupUiState
import com.nexusfiles.app.ui.modelsetup.ModelSetupViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val fakeEmbeddingEntry = ModelEntry(
    id = "all-minilm-l6-v2-quantized",
    type = "embeddings",
    filename = "all-MiniLM-L6-v2-q8.onnx",
    displayName = "Semantic Search Model",
    description = "Enables smart semantic search (23 MB)",
    url = "https://example.com/model.onnx",
    sha256 = "PLACEHOLDER_VERIFY_AT_DOWNLOAD",
    sizeBytes = 23_000_000L,
    required = true,
    minRamGb = 0,
)

private val fakeManifest = ModelManifest(version = 1, models = listOf(fakeEmbeddingEntry))

@OptIn(ExperimentalCoroutinesApi::class)
class ModelSetupViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before fun setUp() { Dispatchers.setMain(testDispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }

    /**
     * When loadManifest throws, the ViewModel should expose an Error state.
     */
    @Test
    fun `manifest load error sets Error state`() = runTest {
        val repository: ModelRepository = mockk()
        coEvery { repository.loadManifest() } throws RuntimeException("asset not found")

        val viewModel = ModelSetupViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Error state, got $state", state is ModelSetupUiState.Error)
        assertTrue(
            "Error message should mention the cause",
            (state as ModelSetupUiState.Error).message.contains("asset not found"),
        )
    }

    /**
     * When loadManifest succeeds, the ViewModel should expose a Ready state.
     */
    @Test
    fun `manifest load success sets Ready state`() = runTest {
        val repository: ModelRepository = mockk()
        coEvery { repository.loadManifest() } returns fakeManifest
        every { repository.isModelPresent(any()) } returns false
        every { repository.isEmbeddingsReady() } returns false

        val viewModel = ModelSetupViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue("Expected Ready state, got $state", state is ModelSetupUiState.Ready)
    }

    /**
     * canContinue is false when embeddings are not yet downloaded.
     */
    @Test
    fun `canContinue is false when embeddings not ready`() = runTest {
        val repository: ModelRepository = mockk()
        coEvery { repository.loadManifest() } returns fakeManifest
        every { repository.isModelPresent(any()) } returns false
        every { repository.isEmbeddingsReady() } returns false

        val viewModel = ModelSetupViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value as ModelSetupUiState.Ready
        assertTrue("canContinue should be false", !state.canContinue)
    }

    /**
     * canContinue is true when embeddings are ready.
     */
    @Test
    fun `canContinue is true when embeddings ready`() = runTest {
        val repository: ModelRepository = mockk()
        coEvery { repository.loadManifest() } returns fakeManifest
        every { repository.isModelPresent(any()) } returns true
        every { repository.isEmbeddingsReady() } returns true

        val viewModel = ModelSetupViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value as ModelSetupUiState.Ready
        assertTrue("canContinue should be true", state.canContinue)
    }
}
