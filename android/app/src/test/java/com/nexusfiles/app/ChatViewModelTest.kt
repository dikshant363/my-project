package com.nexusfiles.app

import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import com.nexusfiles.app.ui.chat.ChatUiState
import com.nexusfiles.app.ui.chat.ChatViewModel
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: NexusCoreRepository
    private lateinit var modelRepository: ModelRepository
    private lateinit var holder: ScanResultHolder

    @Before fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = mockk()
        modelRepository = mockk()
        holder = fakeScanResultHolder()
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `initial state is ModelNotReady when LLM not present`() {
        every { modelRepository.isLlmReady() } returns false
        val viewModel = ChatViewModel(repository, modelRepository, holder)
        assertTrue(viewModel.uiState.value is ChatUiState.ModelNotReady)
    }

    @Test
    fun `initial state is Conversation when LLM present`() {
        every { modelRepository.isLlmReady() } returns true
        val viewModel = ChatViewModel(repository, modelRepository, holder)
        assertTrue(viewModel.uiState.value is ChatUiState.Conversation)
    }

    @Test
    fun `sendMessage adds user and assistant messages`() = runTest {
        every { modelRepository.isLlmReady() } returns true
        val fakeResponse = uniffi.nexus_core.ChatResponse(
            content = "Here are your files",
            citedFilePaths = listOf("/sdcard/test.jpg"),
            toolCallsMade = listOf("Searching for \"test\"…"),
        )
        coEvery { repository.chatWithFiles(any()) } returns Result.success(fakeResponse)

        val viewModel = ChatViewModel(repository, modelRepository, holder)
        viewModel.sendMessage("show me my photos")
        advanceUntilIdle()

        val state = viewModel.uiState.value as ChatUiState.Conversation
        assertEquals(2, state.messages.size)
        assertEquals("user", state.messages[0].role)
        assertEquals("assistant", state.messages[1].role)
        assertEquals("Here are your files", state.messages[1].content)
        assertFalse(state.isThinking)
    }
}
