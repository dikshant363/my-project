package com.nexusfiles.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexusfiles.app.data.ModelRepository
import com.nexusfiles.app.data.NexusCoreRepository
import com.nexusfiles.app.data.ScanResultHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatUiMessage(
    val role: String,        // "user" | "assistant"
    val content: String,
    val citedFiles: List<String> = emptyList(),
    val toolCallsVisible: List<String> = emptyList(),
    val isThinking: Boolean = false,
)

sealed interface ChatUiState {
    data object Ready : ChatUiState
    data class Conversation(
        val messages: List<ChatUiMessage>,
        val isThinking: Boolean,
    ) : ChatUiState
    data class ModelNotReady(val reason: String) : ChatUiState
}

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val repository: NexusCoreRepository,
    private val modelRepository: ModelRepository,
    private val scanResultHolder: ScanResultHolder,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ChatUiState>(
        if (modelRepository.isLlmReady()) ChatUiState.Conversation(emptyList(), false)
        else ChatUiState.ModelNotReady("Download the AI model to enable chat")
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val history = mutableListOf<uniffi.nexus_core.ChatMessage>()

    fun sendMessage(text: String) {
        if (text.isBlank()) return
        // Guard against concurrent sends: ignore new messages while the LLM is
        // still processing the previous one (prevents history corruption).
        val conversationState = _uiState.value as? ChatUiState.Conversation
        if (conversationState?.isThinking == true) return
        val userMsg = ChatUiMessage(role = "user", content = text)
        val current = conversationState?.messages ?: emptyList()

        _uiState.value = ChatUiState.Conversation(
            messages = current + userMsg + ChatUiMessage(role = "assistant", content = "", isThinking = true),
            isThinking = true,
        )

        history.add(uniffi.nexus_core.ChatMessage(role = "user", content = text))

        viewModelScope.launch {
            repository.chatWithFiles(history.toList())
                .onSuccess { response ->
                    val assistantMsg = ChatUiMessage(
                        role = "assistant",
                        content = response.content,
                        citedFiles = response.citedFilePaths,
                        toolCallsVisible = response.toolCallsMade,
                        isThinking = false,
                    )
                    history.add(uniffi.nexus_core.ChatMessage(role = "assistant", content = response.content))
                    val msgs = (current + userMsg + assistantMsg)
                    _uiState.value = ChatUiState.Conversation(messages = msgs, isThinking = false)
                }
                .onFailure { error ->
                    val errorMsg = ChatUiMessage(
                        role = "assistant",
                        content = "Sorry, I encountered an error: ${error.message}",
                        isThinking = false,
                    )
                    _uiState.value = ChatUiState.Conversation(
                        messages = current + userMsg + errorMsg,
                        isThinking = false,
                    )
                }
        }
    }

    fun clearHistory() {
        history.clear()
        _uiState.value = if (modelRepository.isLlmReady())
            ChatUiState.Conversation(emptyList(), false)
        else
            ChatUiState.ModelNotReady("Download the AI model to enable chat")
    }
}
