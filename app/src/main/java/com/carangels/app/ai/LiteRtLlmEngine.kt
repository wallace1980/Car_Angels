package com.carangels.app.ai

import android.content.Context
import android.util.Log
import com.carangels.app.UserException
import com.carangels.app.data.ChatRole
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ThinkingConfig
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
    private val files: ModelFiles,
) : LlmEngine {
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    // Guards everything below. Held for a whole answer, so a model is never closed while it is writing.
    private val mutex = Mutex()
    private var engine: Engine? = null

    override suspend fun load(model: File, choice: Accelerator?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            close()
            files.beginStart(model)
            var result = open(model, choice)
            files.endStart()
            // A new version that does not start gives way to the one before it. A choice the app refuses says nothing about it.
            if (result is EngineState.Failed) {
                if (result.reason !is UserException && files.reject(model)) result = open(model, choice)
            } else {
                files.accept(model)
            }
            _state.value = result
        }
    }

    private fun open(model: File, choice: Accelerator?): EngineState = try {
        val device = probe.profile()
        val plan = InferencePlanner.plan(model.name, model.length(), device, choice, settings.crashed)
        val used = openFirstWorking(model, plan, device.cpuThreads)
        settings.lastModel = model.name
        EngineState.Ready(model.name, used)
    } catch (e: Exception) {
        Log.w(TAG, "Could not load ${model.name}", e)
        EngineState.Failed(model.name, e)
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
                    // Room for the instructions, excerpts, recent questions and the answer. More would cost memory.
                    maxNumTokens = MAX_TOKENS,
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
            // Every question gets a new conversation. Old excerpts would otherwise fill the model's memory, and
            // nothing from one car can reach another.
            conversationFor(request).use { conversation ->
                val answer = StringBuilder()
                var finished = false
                try {
                    conversation.sendMessageStream(request.question).collect {
                        answer.append(it.toString())
                        emit(answer.toString())
                    }
                    finished = true
                } finally {
                    if (!finished) runCatching { conversation.cancelProcess() }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun conversationFor(request: ChatRequest): Conversation =
        checkNotNull(engine) { "no model is loaded" }.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(request.instructions),
                initialMessages = request.history.map {
                    when (it.role) {
                        ChatRole.OWNER -> Message.user(it.text)
                        ChatRole.ASSISTANT -> Message.model(it.text)
                    }
                },
                // Hidden reasoning makes a phone several times slower, and the facts come from the documents.
                thinkingConfig = ThinkingConfig(enableThinking = false),
            ),
        )

    private fun close() {
        engine?.close()
        engine = null
    }

    private companion object {
        const val TAG = "LiteRtLlmEngine"
        const val MAX_TOKENS = 4096
    }
}
