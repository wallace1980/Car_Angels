package com.carangels.app.ai

import com.carangels.app.data.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.lastOrNull
import java.io.File

sealed interface EngineState {
    data object Idle : EngineState

    /**
     * @param since when it started, on the clock of `SystemClock.elapsedRealtime`
     * @param expectedMs how long it took last time, or a guess from the size of the file
     * @param first true when this model never started this way. The phone then prepares the weights, once.
     */
    data class Loading(val model: String, val accelerator: Accelerator, val since: Long, val expectedMs: Long, val first: Boolean) : EngineState

    /**
     * @param context how much text the model keeps in mind, in tokens
     * @param senses true when it understands pictures and speech
     */
    data class Ready(val model: String, val accelerator: Accelerator, val context: Int, val senses: Boolean) : EngineState
    data class Failed(val model: String, val reason: Throwable) : EngineState
}

/**
 * One question about one car. [question] already includes the document excerpts to use.
 *
 * @param pictures JPEG files the model looks at, for models with senses
 * @param sound a WAV file of at most 30 seconds it listens to
 * @param limit the most tokens to write
 * @param background true for work nobody waits for. It stops with [InterruptedByOwner] as soon as someone does.
 */
data class ChatRequest(
    val instructions: String,
    val history: List<ChatMessage>,
    val question: String,
    val pictures: List<ByteArray> = emptyList(),
    val sound: ByteArray? = null,
    val limit: Int = 1600,
    val background: Boolean = false,
)

/** Work in the background made room for a question of the owner. It can be tried again later. */
class InterruptedByOwner : Exception("The owner asked something")

/** The on-device model. Only one is in memory at a time. */
interface LlmEngine {
    val state: StateFlow<EngineState>

    suspend fun load(model: File)

    suspend fun unload()

    /** Emits the answer so far, growing as the model writes. The last one can be shorter, when the model began to repeat itself. */
    fun reply(request: ChatRequest): Flow<String>
}

/** The complete answer to a question that is not part of a conversation. */
suspend fun LlmEngine.answer(instructions: String, question: String, limit: Int = 1400): String =
    reply(ChatRequest(instructions, emptyList(), question, limit = limit)).lastOrNull().orEmpty()
