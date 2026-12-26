package com.carangels.app.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import com.carangels.app.LanguageSetting
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ListenProblem {
    data object NothingHeard : ListenProblem

    /** The phone has no speech recognition. */
    data object NoService : ListenProblem

    /** Only a service that may use the internet can do it, and the owner has not agreed yet. */
    data object NeedsOnline : ListenProblem

    /** The phone is fetching what it needs to understand the language by itself. */
    data object LanguageComing : ListenProblem
    data object NoConnection : ListenProblem
    data class Other(val code: Int) : ListenProblem
}

/**
 * Turns speech into text with the phone's own recognition. It runs on the phone where that is possible. The app never
 * stores the sound. Call everything from the main thread.
 *
 * Android says nothing when a speech service crashes. [watch] therefore ends the listening after a time without any sign.
 */
class Listener(
    private val app: Context,
    private val language: LanguageSetting,
    /** Whether the phone can recognise speech without the internet. */
    private val hasOnDevice: () -> Boolean = { SpeechRecognizer.isOnDeviceRecognitionAvailable(app) },
) {
    /** @param level how loud the voice is, from 0 to 1 */
    data class Hearing(val text: String, val level: Float)

    private val _hearing = MutableStateFlow<Hearing?>(null)

    /** What was heard so far, or null when the microphone is off. */
    val hearing: StateFlow<Hearing?> = _hearing.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    /** Changes with every use, so late messages about an older one are ignored. */
    private var round = 0

    /**
     * @param online whether the voice may go over the internet when the phone cannot do it alone
     * @param names words to expect, such as the name of the car
     */
    fun start(online: Boolean, names: List<String>, onText: (String) -> Unit, onProblem: (ListenProblem) -> Unit) {
        cancel()
        val wanted = language.speechLocale
        when {
            hasOnDevice() -> {
                _hearing.value = Hearing("", 0f)
                val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(app).also { this.recognizer = it }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listenIfKnown(recognizer, wanted, online, names, onText, onProblem)
                else listen(recognizer, wanted, names, onText) { onDeviceProblem(it, online, names, onText, onProblem) }
            }
            else -> startOnline(online, names, onText, onProblem)
        }
    }

    private fun startOnline(allowed: Boolean, names: List<String>, onText: (String) -> Unit, onProblem: (ListenProblem) -> Unit) {
        cancel()
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return onProblem(ListenProblem.NoService)
        if (!allowed) return onProblem(ListenProblem.NeedsOnline)
        _hearing.value = Hearing("", 0f)
        val recognizer = SpeechRecognizer.createSpeechRecognizer(app).also { this.recognizer = it }
        listen(recognizer, language.speechLocale, names, onText) { onProblem(problem(it)) }
    }

    /** Android 13 and later can tell in advance whether the phone understands a language by itself, and can fetch it. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun listenIfKnown(
        recognizer: SpeechRecognizer, wanted: Locale, online: Boolean, names: List<String>, onText: (String) -> Unit, onProblem: (ListenProblem) -> Unit,
    ) {
        val current = round
        watch { onProblem(ListenProblem.Other(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)) }
        val callback = object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (current != round) return
                val installed = best(support.installedOnDeviceLanguages, wanted)
                val possible = best(support.supportedOnDeviceLanguages + support.pendingOnDeviceLanguages, wanted)
                when {
                    installed != null -> listen(recognizer, installed, names, onText) { onDeviceProblem(it, online, names, onText, onProblem) }
                    possible != null -> {
                        fetch(recognizer, possible)
                        // The owner does not have to wait for it when the other service is allowed.
                        if (online && SpeechRecognizer.isRecognitionAvailable(app)) startOnline(true, names, onText, onProblem) else {
                            cancel()
                            onProblem(ListenProblem.LanguageComing)
                        }
                    }
                    else -> startOnline(online, names, onText, onProblem)
                }
            }

            override fun onError(error: Int) {
                // Not every phone can answer this question. Trying shows it too.
                if (current == round) listen(recognizer, wanted, names, onText) { onDeviceProblem(it, online, names, onText, onProblem) }
            }
        }
        recognizer.checkRecognitionSupport(intent(wanted, names), app.mainExecutor, callback)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun fetch(recognizer: SpeechRecognizer, locale: Locale) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return recognizer.triggerModelDownload(intent(locale, emptyList()))
            recognizer.triggerModelDownload(intent(locale, emptyList()), app.mainExecutor, object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) = Unit
                override fun onSuccess() = Unit
                override fun onScheduled() = Unit
                override fun onError(error: Int) {
                    Log.w(TAG, "The language could not be fetched: $error")
                }
            })
        }.onFailure { Log.w(TAG, "The language could not be fetched", it) }
    }

    private fun onDeviceProblem(code: Int, online: Boolean, names: List<String>, onText: (String) -> Unit, onProblem: (ListenProblem) -> Unit) {
        val unknownLanguage = code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
        if (unknownLanguage) startOnline(online, names, onText, onProblem) else onProblem(problem(code))
    }

    private fun problem(code: Int): ListenProblem = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ListenProblem.NothingHeard
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> ListenProblem.NoConnection
        else -> ListenProblem.Other(code)
    }

    private fun listen(recognizer: SpeechRecognizer, locale: Locale, names: List<String>, onText: (String) -> Unit, onError: (Int) -> Unit) {
        val current = round
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = alive()
            override fun onBeginningOfSpeech() = alive()
            override fun onBufferReceived(buffer: ByteArray?) = alive()
            override fun onEndOfSpeech() = alive()
            override fun onEvent(eventType: Int, params: Bundle?) = alive()

            override fun onRmsChanged(rmsdB: Float) = change { copy(level = (rmsdB / 10).coerceIn(0f, 1f)) }

            fun alive() {
                if (current == round) watch { end(null, SpeechRecognizer.ERROR_SERVER_DISCONNECTED) }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults.text()?.let { change { copy(text = it) } }
            }

            override fun onResults(results: Bundle?) = end(results.text(), SpeechRecognizer.ERROR_NO_MATCH)

            override fun onError(error: Int) = end(null, error)

            /** Some services end with an error although they had understood something. */
            private fun end(text: String?, error: Int) {
                if (current != round) return
                val heard = text ?: _hearing.value?.text?.takeIf { it.isNotBlank() }
                cancel()
                if (heard != null) onText(heard) else {
                    Log.w(TAG, "Nothing understood, code $error")
                    onError(error)
                }
            }

            private fun change(to: Hearing.() -> Hearing) {
                alive()
                if (current == round) _hearing.value = _hearing.value?.to()
            }
        }
        recognizer.setRecognitionListener(listener)
        listener.alive()
        recognizer.startListening(intent(locale, names))
    }

    private fun Bundle?.text(): String? = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun intent(locale: Locale, names: List<String>) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        // Time to think in the middle of a question.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_000L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && names.isNotEmpty()) {
            putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(names))
        }
    }

    /** Runs [onSilence] when the speech service gives no sign for a while. Each call starts the wait anew. */
    private fun watch(onSilence: () -> Unit) {
        main.removeCallbacksAndMessages(null)
        val current = round
        main.postDelayed({
            if (current == round) {
                Log.w(TAG, "The speech service does not answer")
                cancel()
                onSilence()
            }
        }, PATIENCE)
    }

    /** Ends listening and uses what was said. */
    fun finish() {
        recognizer?.stopListening()
    }

    /** Ends listening and forgets what was said. */
    fun cancel() {
        round++
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        _hearing.value = null
    }

    companion object {
        private const val TAG = "Listener"
        private const val PATIENCE = 10_000L

        /** The entry of [tags] for the language of [wanted], if possible also for its country. */
        fun best(tags: List<String>, wanted: Locale): Locale? = tags.map(Locale::forLanguageTag).filter { it.language == wanted.language }
            .let { same -> same.find { it.country == wanted.country } ?: same.firstOrNull() }
    }
}
