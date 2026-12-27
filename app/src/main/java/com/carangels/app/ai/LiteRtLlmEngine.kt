package com.carangels.app.ai

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.carangels.app.UserException
import com.carangels.app.data.ChatRole
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.NoRepeatNgramConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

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

    /** Questions of the owner that wait for the model or are being answered. */
    private val ownerWaits = AtomicInteger()

    override suspend fun load(model: File) = withContext(Dispatchers.IO) {
        asOwner {
            close()
            files.beginStart(model)
            var result = open(model)
            files.endStart()
            // A new version that does not start gives way to the one before it. A model the app refuses says nothing about it.
            if (result is EngineState.Failed) {
                if (result.reason !is UserException && files.reject(model)) result = open(model)
            } else {
                files.accept(model)
            }
            _state.value = result
        }
    }

    private fun open(model: File): EngineState = try {
        val entry = ModelCatalog.byFile(model.name)
        val plan = InferencePlanner.plan(
            model.name, model.length(), probe.profile(), settings.crashed, settings.speeds(model.name),
            modelContext = entry?.context ?: InferencePlanner.SMALL_CONTEXT,
        )
        val ready = openFirstWorking(model, plan, entry?.senses == true)
        settings.lastModel = model.name
        ready
    } catch (e: Exception) {
        Log.w(TAG, "Could not load ${model.name}", e)
        EngineState.Failed(model.name, e)
    }

    private fun openFirstWorking(model: File, plan: RunPlan, senses: Boolean): EngineState.Ready {
        var failure: Exception? = null
        // The parts for pictures and speech need extra memory. Without them the model still answers questions.
        for (accelerator in plan.accelerators) for (withSenses in if (senses) listOf(true, false) else listOf(false)) {
            val since = SystemClock.elapsedRealtime()
            val before = settings.loadTime(model.name, accelerator)
            _state.value = EngineState.Loading(model.name, accelerator, since, before ?: guess(model), first = before == null)
            settings.beginAttempt(accelerator)
            val cpu = Backend.CPU(threadCount = plan.threads)
            val candidate = Engine(
                EngineConfig(
                    modelPath = model.path,
                    backend = when (accelerator) {
                        Accelerator.NPU -> Backend.NPU(nativeLibraryDir = probe.nativeLibraryDir)
                        Accelerator.GPU -> Backend.GPU()
                        Accelerator.CPU -> cpu
                    },
                    visionBackend = if (!withSenses) null else if (accelerator == Accelerator.GPU) Backend.GPU() else cpu,
                    audioBackend = if (withSenses) cpu else null,
                    // Room for the instructions, excerpts, recent questions and the answer. More would cost memory.
                    maxNumTokens = plan.context,
                    maxNumImages = if (withSenses) MAX_PICTURES else null,
                    // Keeps the prepared weights, which makes the next load much faster.
                    cacheDir = context.cacheDir.path,
                ),
            )
            try {
                candidate.initialize()
                engine = candidate
                val took = SystemClock.elapsedRealtime() - since
                settings.setLoadTime(model.name, accelerator, took)
                Log.i(TAG, "${model.name} on $accelerator, ${plan.threads} threads, context ${plan.context}, senses $withSenses, in $took ms")
                return EngineState.Ready(model.name, accelerator, plan.context, withSenses)
            } catch (e: Exception) {
                Log.w(TAG, "${model.name} failed on $accelerator, senses $withSenses", e)
                failure = e
                runCatching { candidate.close() }
            } finally {
                settings.endAttempt(accelerator)
            }
        }
        throw checkNotNull(failure)
    }

    /** For the progress bar of a first start: phones prepare about 150 MB of weights in a second. */
    private fun guess(model: File) = 3_000 + model.length() / 150_000

    override suspend fun unload() = withContext(Dispatchers.IO) {
        asOwner {
            close()
            settings.lastModel = null
            _state.value = EngineState.Idle
        }
    }

    override fun reply(request: ChatRequest): Flow<String> = flow {
        if (request.background) {
            mutex.withLock { write(request) { emit(it) } }
        } else {
            asOwner { write(request) { emit(it) } }
        }
    }.flowOn(Dispatchers.IO)

    /** Work in the background stops while someone waits here. */
    private suspend fun asOwner(block: suspend () -> Unit) {
        ownerWaits.incrementAndGet()
        try {
            mutex.withLock { block() }
        } finally {
            ownerWaits.decrementAndGet()
        }
    }

    private suspend fun write(request: ChatRequest, emit: suspend (String) -> Unit) {
        val ready = _state.value as? EngineState.Ready
        val senses = ready?.senses == true
        // Every question gets a new conversation. Old excerpts would otherwise fill the model's memory, and
        // nothing from one car can reach another.
        conversationFor(request).use { conversation ->
            val answer = StringBuilder()
            val guard = LoopGuard()
            val start = SystemClock.elapsedRealtime()
            var firstAt = 0L
            var finished = false
            try {
                val parts = buildList {
                    if (senses) request.pictures.take(MAX_PICTURES).forEach { add(Content.ImageBytes(it)) }
                    if (senses) request.sound?.let { add(Content.AudioBytes(it)) }
                    add(Content.Text(request.question))
                }
                var kept: String? = null
                conversation.sendMessageStream(
                    Contents.of(parts),
                    // The first protection against circles. LoopGuard is the second, for rounds that differ a little.
                    noRepeatNgramConfig = NoRepeatNgramConfig(NO_REPEAT, NO_REPEAT_WINDOW),
                    maxOutputToken = request.limit,
                ).takeWhile { kept == null }.collect {
                    if (request.background && ownerWaits.get() > 0) throw InterruptedByOwner()
                    if (firstAt == 0L) firstAt = SystemClock.elapsedRealtime()
                    answer.append(it.toString())
                    kept = guard.check(answer.toString())
                    if (kept != null) Log.i(TAG, "Stopped an answer that went in circles after ${answer.length} characters")
                    emit(kept ?: answer.toString())
                }
                finished = kept == null
            } finally {
                if (!finished) runCatching { conversation.cancelProcess() }
            }
            if (ready != null && firstAt > 0 && request.sound == null) {
                measure(ready, request, answer.length, firstAt - start, SystemClock.elapsedRealtime() - firstAt)
            }
        }
    }

    /** Remembers the speed, which decides how the model starts next time. Short texts say little about it. */
    private fun measure(ready: EngineState.Ready, request: ChatRequest, written: Int, readMs: Long, writeMs: Long) {
        val read = request.instructions.length + request.question.length + request.history.sumOf { it.text.length } + request.pictures.take(MAX_PICTURES).size * PICTURE_AS_TEXT
        if (read < 1_500 || written < 200) return
        val speed = Speed((readMs * 1000 / read).toInt(), (writeMs * 1000 / written).toInt())
        settings.addSpeed(ready.model, ready.accelerator, speed)
        Log.i(TAG, "Read $read characters in $readMs ms, wrote $written in $writeMs ms on ${ready.accelerator}")
    }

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
        const val MAX_PICTURES = 4

        /** A picture fills as much of the memory as this many characters. */
        const val PICTURE_AS_TEXT = 1_000

        /** So many words or pieces of words in the same order do not come twice, except in a circle. */
        const val NO_REPEAT = 32
        const val NO_REPEAT_WINDOW = 1024
    }
}
