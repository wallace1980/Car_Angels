package com.carangels.app.data

import android.graphics.Bitmap
import android.util.Log
import com.carangels.app.AppLanguage
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.InterruptedByOwner
import com.carangels.app.ai.LlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream

/**
 * Lets a model that can see and hear look at the photos and videos of each car, and listen to what is said in them. It
 * writes down what it finds, so the assistant can use a video like a page of the manual, also with another model.
 *
 * Runs in the background while such a model is loaded, and makes room as soon as the owner asks something.
 */
class DocumentStudy(
    private val dao: GarageDao,
    private val files: GarageFiles,
    private val pictures: PagePictures,
    private val llm: LlmEngine,
    private val language: () -> AppLanguage,
) {
    data class Progress(val documentId: String, val done: Int, val all: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    // The owner can ask for a second look while the first one goes on.
    private val mutex = Mutex()

    /** @param paused true while something more urgent needs the model */
    fun start(scope: CoroutineScope, paused: Flow<Boolean>) {
        scope.launch(Dispatchers.IO) {
            combine(llm.state.map { (it as? EngineState.Ready)?.senses == true }, dao.observeNextToStudy().map { it?.id }, paused) { able, next, wait -> next.takeIf { able && !wait } }
                .distinctUntilChanged()
                .collectLatest { id -> if (id != null) study(id) }
        }
    }

    /** Looks at a photo or video again with the model of now. What an earlier one saw stays until there is something new. */
    suspend fun lookAgain(documentId: String) = study(documentId, again = true)

    private suspend fun study(documentId: String, again: Boolean = false) = mutex.withLock { studyNow(documentId, again) }

    private suspend fun studyNow(documentId: String, again: Boolean) {
        val document = dao.document(documentId) ?: return
        try {
            val pages = dao.pagesOf(documentId)
            val video = if (document.kind == DocumentKind.VIDEO) VideoReader(files.document(document)) else null
            pages.forEachIndexed { index, page ->
                _progress.value = Progress(documentId, index, pages.size)
                // Already done before the app was closed.
                if (!again && StudyText.isStudied(page.text)) return@forEachIndexed
                val until = pages.getOrNull(index + 1)?.let { VideoReader.second(it.number) } ?: video?.seconds
                val seen = pictures.load(document, page.number, PICTURE_WIDTH)?.let { patiently(StudyText.LOOK, StudyText.look(document.title, language()), picture = jpeg(it)) }
                val heard = video?.let { listen(it, VideoReader.second(page.number), checkNotNull(until)) }
                if (dao.document(documentId) == null) return
                if (again && seen.isNullOrBlank() && heard.isNullOrBlank()) return@forEachIndexed
                dao.addPage(page.copy(id = 0, text = StudyText.add(StudyText.forget(page.text), seen.orEmpty(), heard.orEmpty())))
            }
            dao.setStudied(documentId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // The model, the decoder or the file can fail. The document stays searchable without this.
            Log.w(TAG, "Could not study a ${document.kind}", e)
            dao.setStudied(documentId)
        } finally {
            _progress.value = null
        }
    }

    private suspend fun listen(video: VideoReader, from: Int, until: Int): String {
        val words = StringBuilder()
        for (start in from until until step LISTEN_AT_ONCE) {
            val sound = video.sound((start - OVERLAP).coerceAtLeast(0), minOf(until, start + LISTEN_AT_ONCE) + OVERLAP) ?: continue
            words.append(StudyText.spoken(patiently(StudyText.LISTEN, StudyText.TRANSCRIBE, sound = sound))).append(' ')
        }
        return words.toString().trim()
    }

    /** Tries again after the owner's question was answered. */
    private suspend fun patiently(instructions: String, question: String, picture: ByteArray? = null, sound: ByteArray? = null): String {
        while (true) {
            try {
                return llm.reply(ChatRequest(instructions, emptyList(), question, listOfNotNull(picture), sound, limit = 260, background = true)).lastOrNull().orEmpty()
            } catch (_: InterruptedByOwner) {
                delay(3_000)
            }
        }
    }

    companion object {
        private const val TAG = "DocumentStudy"
        const val PICTURE_WIDTH = 768

        /** So no word is lost where one moment ends and the next begins. */
        private const val OVERLAP = 1
        private const val LISTEN_AT_ONCE = VideoReader.LONGEST_SOUND - 2 * OVERLAP

        fun jpeg(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }
}

/** What the model is asked about a picture or a sound, and how the result is kept with the text of the page. */
object StudyText {
    const val LOOK = "You describe pictures for a car mechanic. You only name what you can clearly see."
    const val LISTEN = "You write down what is said in recordings, word for word."
    const val TRANSCRIBE = "Write down what is said in this recording, in the language of the speaker. If nobody speaks, write NOTHING."

    // Printed in the page text, so they are also what the assistant reads.
    private const val SEEN = "What the picture shows: "
    private const val HEARD = "What is said: "
    private const val NOTHING = "What the picture shows: nothing new."

    fun look(title: String, language: AppLanguage) =
        "This picture belongs to \"$title\". Say in at most 60 words which car parts, tools and actions it shows, and copy every label, number and arrow that matters for the job. " +
            "Do not guess the name of a part you do not recognise. Write in ${language.englishName}."

    fun isStudied(text: String) = SEEN in text || HEARD in text

    /** The text of the page without what a model saw and heard. */
    fun forget(text: String) = text.lines().filterNot { it.startsWith(SEEN.trim()) || it.startsWith(HEARD.trim()) }.joinToString("\n")

    fun add(text: String, seen: String, heard: String): String = buildString {
        append(text.trimEnd())
        append('\n').append(if (seen.isBlank()) NOTHING else SEEN + seen.flat())
        if (heard.isNotBlank()) append('\n').append(HEARD).append(heard.flat())
    }

    /** Models answer a silent recording in many ways. */
    fun spoken(answer: String): String {
        val text = answer.flat().trim('"', ' ')
        val silent = text.length < 60 && Regex("(?i)\\bnothing\\b|no speech|nobody|no one|silen|inaudible").containsMatchIn(text)
        return if (silent) "" else text
    }

    private fun String.flat() = replace("**", "").replace(Regex("\\s+"), " ").trim()
}
