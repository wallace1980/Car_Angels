package com.carangels.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpeakerProblem {
    /** The phone has no speech output at all. */
    NO_ENGINE,

    /** It has one, but no voice on the phone for the language of the app. */
    NO_VOICE,
}

/**
 * Reads answers aloud with the phone's own voice. It only uses voices that work without the internet, because answers
 * stay on the phone. Call everything from the main thread.
 */
class Speaker(private val app: Context, private val language: LanguageSetting) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(AudioManager::class.java)
    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(sound)
        // A phone call ends the reading. The answer stays on the screen.
        .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stop() }, main)
        .build()

    private var engine: TextToSpeech? = null
    private var ready = false

    /** Sentences that came before the engine was ready. */
    private val early = mutableListOf<String>()

    /** Changes with every reading, so late messages about an older one are ignored. */
    private var round = 0
    private var open = 0
    private var complete = false

    private val _reading = MutableStateFlow<Long?>(null)

    /** The id of the message being read, [NEW] for an answer that is still being written, or null. */
    val reading: StateFlow<Long?> = _reading.asStateFlow()

    private val _problem = MutableStateFlow<SpeakerProblem?>(null)
    val problem: StateFlow<SpeakerProblem?> = _problem.asStateFlow()

    fun read(id: Long, text: String) {
        start(id)
        SentenceReader().next(text, finished = true).forEach(::add)
        finish()
    }

    /** Begins a reading. Follow with [add] for each sentence, and [finish]. */
    fun start(id: Long) {
        stop()
        _problem.value = null
        _reading.value = id
        if (engine == null) {
            ready = false
            lateinit var created: TextToSpeech
            created = TextToSpeech(app) { status -> main.post { if (engine === created) prepared(status) } }
            created.setOnUtteranceProgressListener(progress)
            engine = created
        } else if (ready && !useVoice()) {
            fail(SpeakerProblem.NO_VOICE)
        }
    }

    private fun prepared(status: Int) {
        if (status != TextToSpeech.SUCCESS) return fail(SpeakerProblem.NO_ENGINE)
        engine?.setAudioAttributes(sound)
        ready = true
        if (_reading.value == null) return
        if (!useVoice()) return fail(SpeakerProblem.NO_VOICE)
        val waiting = early.toList()
        early.clear()
        waiting.forEach(::speak)
        endIfDone()
    }

    /** @return false when the phone has no voice of its own for the language */
    private fun useVoice(): Boolean {
        val engine = engine ?: return false
        val locale = language.speechLocale
        // Asking in this order keeps the voice the owner chose in the phone's settings.
        if (engine.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE && engine.voice?.isOnPhone == true) return true
        val voice = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == locale.language && it.isOnPhone }
            .maxWithOrNull(compareBy<Voice> { it.locale.country == locale.country }.thenBy { it.quality }) ?: return false
        return engine.setVoice(voice) == TextToSpeech.SUCCESS
    }

    private val Voice.isOnPhone get() = !isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()

    fun add(sentence: String) {
        if (_reading.value == null) return
        val words = language.resources()
        val text = SpokenText.clean(
            sentence,
            UnitWords(words.getString(R.string.speech_nm), words.getString(R.string.speech_ftlb), words.getString(R.string.speech_kgm), words.getString(R.string.speech_to), words.getString(R.string.speak_unchecked)),
        )
        if (text.none(Char::isLetterOrDigit)) return
        text.chunked(TextToSpeech.getMaxSpeechInputLength() - 1).forEach { if (ready) speak(it) else early += it }
    }

    private fun speak(text: String) {
        if (_reading.value == null) return
        if (open == 0) audio.requestAudioFocus(focus)
        open++
        if (engine?.speak(text, TextToSpeech.QUEUE_ADD, null, "$round") != TextToSpeech.SUCCESS) fail(SpeakerProblem.NO_ENGINE)
    }

    fun finish() {
        complete = true
        endIfDone()
    }

    /** The answer that is being read was stored and now has an id. */
    fun rename(id: Long) {
        if (_reading.value == NEW) _reading.value = id
    }

    fun stop() {
        round++
        open = 0
        complete = false
        early.clear()
        if (_reading.value == null) return
        engine?.stop()
        audio.abandonAudioFocusRequest(focus)
        _reading.value = null
    }

    fun forgetProblem() {
        _problem.value = null
    }

    private fun fail(problem: SpeakerProblem) {
        Log.w(TAG, "Cannot read aloud: $problem")
        stop()
        // A new engine is asked next time, because the owner may install a voice in between.
        engine?.shutdown()
        engine = null
        _problem.value = problem
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(id: String) = Unit
        override fun onDone(id: String) = report(id)
        override fun onError(id: String, code: Int) {
            Log.w(TAG, "The voice failed with error $code")
            report(id)
        }

        @Deprecated("Android still asks for it", ReplaceWith("onError(id, code)"))
        override fun onError(id: String) = report(id)

        private fun report(id: String) {
            main.post { ended(id.toInt()) }
        }
    }

    private fun ended(finished: Int) {
        if (finished != round) return
        open--
        endIfDone()
    }

    private fun endIfDone() {
        if (complete && ready && open <= 0 && early.isEmpty()) stop()
    }

    companion object {
        const val NEW = 0L
        private const val TAG = "Speaker"
    }
}
