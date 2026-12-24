package com.carangels.app.ai

import android.content.Context
import android.util.Log
import com.carangels.app.data.ChatRole
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Runs .litertlm models with Google's LiteRT-LM on the NPU, GPU or CPU. */
class LiteRtLlmEngine(
    private val context: Context,
    private val probe: DeviceProbe,
    private val settings: AiSettings,
) : LlmEngine {
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    // Guards everything below. Held for a whole answer, so a model is never closed while it is writing.
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var conversationKey: Pair<String, String>? = null

    override suspend fun load(model: File, choice: Accelerator?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            close()
            _state.value = try {
                val device = probe.profile()
                val plan = InferencePlanner.plan(model.name, model.length(), device, choice, settings.crashed)
                val used = openFirstWorking(model, plan, device.cpuThreads)
                settings.lastModel = model.name
                EngineState.Ready(model.name, used)
            } catch (e: Exception) {
                Log.w(TAG, "Could not load ${model.name}", e)
                EngineState.Failed(model.name, e.message ?: e.toString())
            }
        }
    }

    private fun openFirstWorking(model: File, plan: List<Accelerator>, threads: Int): Accelerator {
        var failure: Exception? = null
        for (accelerator in plan) {
            _state.value = EngineState.Loading(model.name, accelerator)
            settings.beginAttempt(accelerator)
            val candidate = Engine(
                EngineConfig(
                    modelPath = model.path,
                    backend = when (accelerator) {
                        Accelerator.NPU -> Backend.NPU(nativeLibraryDir = probe.nativeLibraryDir)
                        Accelerator.GPU -> Backend.GPU()
                        Accelerator.CPU -> Backend.CPU(threadCount = threads)
                    },
                    // Keeps the prepared weights, which makes the next load much faster.
                    cacheDir = context.cacheDir.path,
                ),
            )
            try {
                candidate.initialize()
                engine = candidate
                return accelerator
            } catch (e: Exception) {
                Log.w(TAG, "${model.name} failed on $accelerator", e)
                failure = e
                runCatching { candidate.close() }
            } finally {
                settings.endAttempt(accelerator)
            }
        }
        throw checkNotNull(failure)
    }

    override suspend fun unload() = withContext(Dispatchers.IO) {
        mutex.withLock {
            close()
            settings.lastModel = null
            _state.value = EngineState.Idle
        }
    }

    override fun reply(request: ChatRequest): Flow<String> = flow {
        mutex.withLock {
            val active = conversationFor(request)
            val answer = StringBuilder()
            var finished = false
            try {
                active.sendMessageStream(request.question).collect {
                    answer.append(it.toString())
                    emit(answer.toString())
                }
                finished = true
            } finally {
                // A stopped or failed answer leaves the conversation half-written, so start afresh next time.
                if (!finished) {
                    runCatching { active.cancelProcess() }
                    closeConversation()
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /** Continues the open conversation, or starts a new one when the car or its instructions changed. */
    private fun conversationFor(request: ChatRequest): Conversation {
        val key = request.carId to request.instructions
        conversation?.takeIf { conversationKey == key }?.let { return it }
        closeConversation()
        val opened = checkNotNull(engine) { "no model is loaded" }.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(request.instructions),
                initialMessages = request.history.map {
                    when (it.role) {
                        ChatRole.OWNER -> Message.user(it.text)
                        ChatRole.ASSISTANT -> Message.model(it.text)
                    }
                },
            ),
        )
        conversation = opened
        conversationKey = key
        return opened
    }

    private fun closeConversation() {
        conversation?.close()
        conversation = null
        conversationKey = null
    }

    private fun close() {
        closeConversation()
        engine?.close()
        engine = null
    }

    private companion object {
        const val TAG = "LiteRtLlmEngine"
    }
}
