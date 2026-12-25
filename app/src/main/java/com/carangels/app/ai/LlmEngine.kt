package com.carangels.app.ai

import com.carangels.app.data.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.lastOrNull
import java.io.File

sealed interface EngineState {
    data object Idle : EngineState
    data class Loading(val model: String, val accelerator: Accelerator) : EngineState
    data class Ready(val model: String, val accelerator: Accelerator) : EngineState
    data class Failed(val model: String, val reason: Throwable) : EngineState
}

/** One question about one car. [question] already includes the document excerpts to use. */
data class ChatRequest(
    val instructions: String,
    val history: List<ChatMessage>,
    val question: String,
)

/** The on-device model. Only one is in memory at a time. */
interface LlmEngine {
    val state: StateFlow<EngineState>

    suspend fun load(model: File, choice: Accelerator?)

    suspend fun unload()

    /** Emits the answer so far, growing as the model writes. */
    fun reply(request: ChatRequest): Flow<String>
}

/** The complete answer to a question that is not part of a conversation. */
suspend fun LlmEngine.answer(instructions: String, question: String): String =
    reply(ChatRequest(instructions, emptyList(), question)).lastOrNull().orEmpty()
