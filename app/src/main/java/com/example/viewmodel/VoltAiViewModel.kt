package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AiChargerRecommendation
import com.example.data.remote.NexVoltAiService
import com.example.data.remote.VoltAiContextSnapshot
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "VoltAiViewModel"

data class VoltAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
)

sealed interface AiPickUiState {
    data object Idle : AiPickUiState
    data object Loading : AiPickUiState
    data class Success(val recommendation: AiChargerRecommendation) : AiPickUiState
    data class Error(val message: String) : AiPickUiState
}

sealed interface VoltAiChatStatus {
    data object Idle : VoltAiChatStatus
    data object Loading : VoltAiChatStatus
    data object Streaming : VoltAiChatStatus
    data class Error(val message: String) : VoltAiChatStatus
}

class VoltAiViewModel : ViewModel() {

    private val conversationHistory = mutableListOf<Content>()

    private val _messages = MutableStateFlow<List<VoltAiMessage>>(emptyList())
    val messages: StateFlow<List<VoltAiMessage>> = _messages.asStateFlow()

    private val _chatStatus = MutableStateFlow<VoltAiChatStatus>(VoltAiChatStatus.Idle)
    val chatStatus: StateFlow<VoltAiChatStatus> = _chatStatus.asStateFlow()

    private val _pickState = MutableStateFlow<AiPickUiState>(AiPickUiState.Idle)
    val pickState: StateFlow<AiPickUiState> = _pickState.asStateFlow()

    fun clearChat() {
        conversationHistory.clear()
        _messages.value = emptyList()
        _chatStatus.value = VoltAiChatStatus.Idle
    }

    fun dismissChatError() {
        if (_chatStatus.value is VoltAiChatStatus.Error) {
            _chatStatus.value = VoltAiChatStatus.Idle
        }
    }

    fun sendMessage(userText: String, snapshot: VoltAiContextSnapshot) {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) return
        if (_chatStatus.value is VoltAiChatStatus.Loading || _chatStatus.value is VoltAiChatStatus.Streaming) return

        val userMsg = VoltAiMessage(isUser = true, text = trimmed)
        val assistantMsgId = UUID.randomUUID().toString()
        _messages.update { it + userMsg }
        _chatStatus.value = VoltAiChatStatus.Loading

        viewModelScope.launch {
            try {
                var insertedAssistant = false
                val fullReply = NexVoltAiService.sendChatMessageStream(
                    history = conversationHistory.toList(),
                    userMessage = trimmed,
                    snapshot = snapshot,
                    onPartialText = { partial ->
                        if (partial.isNotEmpty()) {
                            if (!insertedAssistant) {
                                insertedAssistant = true
                                _chatStatus.value = VoltAiChatStatus.Streaming
                                _messages.update {
                                    it + VoltAiMessage(
                                        id = assistantMsgId,
                                        isUser = false,
                                        text = partial,
                                        isStreaming = true,
                                    )
                                }
                            } else {
                                _messages.update { list ->
                                    list.map { msg ->
                                        if (msg.id == assistantMsgId) msg.copy(text = partial, isStreaming = true) else msg
                                    }
                                }
                            }
                        }
                    },
                )

                if (fullReply.isNotBlank()) {
                    conversationHistory.add(content("user") { text(trimmed) })
                    conversationHistory.add(content("model") { text(fullReply) })
                    _messages.update { list ->
                        if (insertedAssistant) {
                            list.map { msg ->
                                if (msg.id == assistantMsgId) msg.copy(text = fullReply, isStreaming = false) else msg
                            }
                        } else {
                            list + VoltAiMessage(id = assistantMsgId, isUser = false, text = fullReply)
                        }
                    }
                    _chatStatus.value = VoltAiChatStatus.Idle
                } else {
                    _chatStatus.value = VoltAiChatStatus.Error("VoltAI returned an empty reply. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "VoltAI chat timed out after fallback attempt", e)
                _chatStatus.value = VoltAiChatStatus.Error("Request timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "VoltAI chat failed", e)
                _chatStatus.value = VoltAiChatStatus.Error(
                    e.localizedMessage ?: "Couldn't reach VoltAI. Please try again."
                )
            }
        }
    }

    fun requestSmartPick(snapshot: VoltAiContextSnapshot) {
        if (_pickState.value is AiPickUiState.Loading) return
        if (snapshot.nearbyStations.isEmpty()) {
            _pickState.value = AiPickUiState.Error("No nearby stations loaded yet. Enable GPS or refresh stations first.")
            return
        }

        _pickState.value = AiPickUiState.Loading
        viewModelScope.launch {
            try {
                val recommendation = NexVoltAiService.recommendBestCharger(snapshot)
                _pickState.value = AiPickUiState.Success(recommendation)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "VoltAI smart pick timed out after fallback attempt", e)
                _pickState.value = AiPickUiState.Error("Recommendation timed out. Tap Retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "VoltAI smart pick failed", e)
                _pickState.value = AiPickUiState.Error(
                    e.localizedMessage ?: "Couldn't pick a charger right now."
                )
            }
        }
    }
}
