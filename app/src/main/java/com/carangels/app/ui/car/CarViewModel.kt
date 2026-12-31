package com.carangels.app.ui.car

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.AppLanguage
import com.carangels.app.ai.CarPrompt
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.CarSpec
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import com.carangels.app.data.DocumentLimitException
import com.carangels.app.data.DocumentStudy
import com.carangels.app.data.FoundPage
import com.carangels.app.data.MessagePicture
import com.carangels.app.data.Note
import com.carangels.app.data.ShownPage
import com.carangels.app.data.SiteFile
import com.carangels.app.data.Umlauts
import com.carangels.app.data.WebPage
import com.carangels.app.data.WebPicture
import com.carangels.app.data.WebSite
import com.carangels.app.guide.JobCard
import com.carangels.app.guide.Procedures
import com.carangels.app.guide.StepSchematic
import com.carangels.app.learn.Learning
import com.carangels.app.learn.LessonText
import com.carangels.app.notes.NoteText
import com.carangels.app.notes.StepFigures
import com.carangels.app.notes.ValueCheck
import com.carangels.app.state.PointText
import com.carangels.app.voice.ListenProblem
import com.carangels.app.voice.SentenceReader
import com.carangels.app.voice.Speaker
import com.carangels.app.web.BrowserSearch
import com.carangels.app.web.WebFetcher
import com.carangels.app.web.WebFindings
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything about a single car. The id is fixed for the life of the screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class CarViewModel(
    val carId: String,
    container: AppContainer,
) : ViewModel() {
    private val garage = container.garage
    private val llm = container.llm
    private val web = container.web
    private val service = container.service
    private val state = container.state
    private val conditions = container.conditions
    private val schematics = container.schematics
    private val stepFigures = container.stepFigures
    val language = container.language
    private val noteWriter = container.notes
    private val guide = container.guide
    private val voice = container.voice
    private val speaker = container.speaker
    private val listener = container.listener
    private val updates = container.updates
    private val learning = container.learning
    private val refresh = container.refresh

    /** A new version of the model in use, or null. */
    val modelReminder = updates.reminder

    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val car = garage.observeCar(carId).stateIn(viewModelScope, sharing, null)

    /** The car's place in the garage, which decides its colour. */
    val place = garage.observeCars().map { cars -> cars.indexOfFirst { it.car.id == carId }.takeIf { it >= 0 } }.stateIn(viewModelScope, sharing, null)
    val documents = garage.observeDocuments(carId).stateIn(viewModelScope, sharing, null)
    val pictures = container.pictures

    /** How many documents the loaded model has taken into account. */
    val refreshStatus = refresh.observe(carId).stateIn(viewModelScope, sharing, null)
    val refreshing = refresh.current
    val engine = llm.state

    val webSites = garage.observeWebSites(carId).stateIn(viewModelScope, sharing, emptyList())
    val scans = container.siteScanner.states
    val scansLeft = container.store.siteScans
    private val scanner = container.siteScanner

    /** The files found by the last scan of each website, by website id. */
    val siteFiles = garage.observeSiteFiles(carId).map { files -> files.groupBy { it.siteId } }.stateIn(viewModelScope, sharing, emptyMap())

    /** How many more documents this car can have. */
    val documentRoom = combine(garage.observeDocuments(carId), container.store.documents.active) { all, plan -> (plan.limit - all.size).coerceAtLeast(0) }
        .stateIn(viewModelScope, sharing, 0)

    val notes = garage.observeNotes(carId).stateIn(viewModelScope, sharing, null)

    val conversations = garage.observeConversations(carId).stateIn(viewModelScope, sharing, emptyList())
    val conversationLimit = container.store.conversations.active
    val conversationCount = garage.observeConversationCount().stateIn(viewModelScope, sharing, 0)

    /** A conversation id, [NEW], or null for the latest one. */
    private val choice = MutableStateFlow<Long?>(null)

    /** Null while a new conversation has no question yet. It is only stored with its first question. */
    val conversation = combine(conversations, choice) { all, id ->
        when (id) {
            null -> all.firstOrNull()
            NEW -> null
            else -> all.find { it.id == id }
        }
    }.stateIn(viewModelScope, sharing, null)

    private val conversationId = conversation.map { it?.id }.distinctUntilChanged()
    val messages = conversationId.flatMapLatest { if (it == null) flowOf(emptyList()) else garage.observeMessages(it) }
        .stateIn(viewModelScope, sharing, emptyList())
    val shownPages = conversationId.flatMapLatest { if (it == null) flowOf(emptyList()) else garage.observeShownPages(it) }
        .stateIn(viewModelScope, sharing, emptyList())
    val links = conversationId.flatMapLatest { if (it == null) flowOf(emptyList()) else garage.observeLinks(it) }
        .stateIn(viewModelScope, sharing, emptyList())

    /** Drawings and photos from web pages, below the answers they came with. */
    val webPictures = conversationId.flatMapLatest { if (it == null) flowOf(emptyList()) else garage.observePictures(it) }
        .stateIn(viewModelScope, sharing, emptyList())

    /** What the assistant is looking at or listening to in the background, or null. */
    val study = container.study.progress

    /** The web switch of a conversation that is not stored yet. */
    var newUsesWeb by mutableStateOf(false)
        private set

    var importing by mutableStateOf(false)
        private set
    var importErrors by mutableStateOf(emptyList<Throwable>())
        private set
    var limitReached by mutableStateOf(false)
        private set

    /** The answer being written, or null when the assistant is not working. */
    var draft by mutableStateOf<String?>(null)
        private set

    /** How many parts of a job card are written, of how many. Null for other answers. */
    var guideStep by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    var searchingWeb by mutableStateOf(false)
        private set
    var webFailed by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<Throwable?>(null)
        private set

    /** What the button that makes a note is doing, or null when it was not used yet. */
    sealed interface NoteState {
        data object Writing : NoteState
        data class Saved(val note: Note) : NoteState
        data class Failed(val reason: Throwable) : NoteState
    }

    var noteState by mutableStateOf<NoteState?>(null)
        private set
    private var writingNote: Job? = null
    private var answering: Job? = null

    /** What the microphone heard so far, or null when it is off. */
    val hearing = listener.hearing
    val readAloud = voice.readAloud

    /** The message being read aloud, or null. */
    val reading = speaker.reading
    val speakerProblem = speaker.problem
    var listenProblem by mutableStateOf<ListenProblem?>(null)
        private set

    init {
        // Bring back the model used last time.
        val last = container.models.models.value.find { it.name == container.aiSettings.lastModel }
        if (last != null && llm.state.value == EngineState.Idle) {
            viewModelScope.launch { llm.load(last) }
        }
    }

    fun photo(car: Car): File? = garage.photoFile(car)

    fun file(document: CarDocument): File = garage.documentFile(document)

    fun file(picture: MessagePicture): File = garage.pictureFile(carId, picture)

    fun addDocuments(sources: List<Uri>) {
        viewModelScope.launch {
            importing = true
            limitReached = false
            val errors = mutableListOf<Throwable>()
            for (source in sources) {
                try {
                    garage.addDocument(carId, source)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: DocumentLimitException) {
                    limitReached = true
                    break
                } catch (e: Exception) { // Other apps supply these files and can fail in any way.
                    errors += e
                }
            }
            importErrors = errors
            importing = false
        }
    }

    /** Lets the loaded model take every document of this car into account. With [again] it starts over. */
    fun refreshDocuments(again: Boolean) {
        viewModelScope.launch { refresh.refresh(carId, again) }
    }

    fun stopRefresh() = refresh.stop(carId)

    fun deleteDocument(document: CarDocument) {
        viewModelScope.launch { garage.deleteDocument(document) }
    }

    fun renameDocument(document: CarDocument, title: String) {
        viewModelScope.launch { garage.renameDocument(document, title) }
    }

    /** Returns false when [typed] is not a web address. */
    fun addWebSite(typed: String): Boolean {
        val url = WebFetcher.address(typed) ?: return false
        viewModelScope.launch { garage.addWebSite(carId, url) }
        return true
    }

    fun deleteWebSite(site: WebSite) {
        scanner.cancel(site)
        viewModelScope.launch { garage.deleteWebSite(site) }
    }

    fun scan(site: WebSite) = scanner.start(site)

    fun cancelScan(site: WebSite) = scanner.cancel(site)

    fun import(site: WebSite, files: List<SiteFile>) = scanner.import(site, files)

    fun file(note: Note): File = garage.noteFile(note)

    /** Writes a PDF summary of the open conversation. */
    fun writeNote() {
        val current = conversation.value ?: return
        if (draft != null || noteState == NoteState.Writing) return
        noteState = NoteState.Writing
        writingNote = viewModelScope.launch {
            noteState = try {
                NoteState.Saved(noteWriter.write(carId, current))
            } catch (e: CancellationException) {
                noteState = null
                throw e
            } catch (e: Exception) { // The model and Android's PDF writer can fail in many ways.
                Log.w("CarViewModel", "No note", e)
                NoteState.Failed(e)
            }
        }
    }

    fun stopNote() {
        writingNote?.cancel()
    }

    fun renameNote(note: Note, title: String) {
        viewModelScope.launch { garage.renameNote(note, title) }
    }

    fun deleteNote(note: Note) {
        if ((noteState as? NoteState.Saved)?.note?.id == note.id) noteState = null
        viewModelScope.launch { garage.deleteNote(note) }
    }

    /** What a web search receives: the make, model and year of the car, and the question. */
    private fun webQuery(car: Car?, question: String) = "${car?.identity.orEmpty()} $question".trim()

    fun searchAddress(engine: BrowserSearch, question: String): String = engine.address(webQuery(car.value, question))

    fun startNewConversation() {
        stop()
        newUsesWeb = false
        clearMessages()
        choice.value = NEW
    }

    fun openConversation(id: Long) {
        if (conversation.value?.id == id) return
        stop()
        clearMessages()
        choice.value = id
    }

    private fun clearMessages() {
        chatError = null
        webFailed = false
        if (noteState != NoteState.Writing) noteState = null
    }

    fun deleteConversation(id: Long) {
        if (conversation.value?.id == id) stop()
        viewModelScope.launch { garage.deleteConversation(carId, id) }
    }

    fun setUseWeb(on: Boolean) {
        val current = conversation.value
        if (current == null) newUsesWeb = on else viewModelScope.launch { garage.setUseWeb(current.id, on) }
    }

    fun ask(typed: String) {
        val question = if (language.current == AppLanguage.GERMAN) Umlauts.restore(typed) else typed
        if (draft != null || noteState == NoteState.Writing) return
        draft = ""
        clearMessages()
        speaker.stop()
        listener.cancel()
        answering = viewModelScope.launch {
            try {
                val current = conversation.value
                val useWeb = current?.useWeb ?: newUsesWeb
                val id = current?.id ?: garage.startConversation(carId, question.take(MAX_TITLE), useWeb).also { choice.value = it }

                val car = checkNotNull(garage.car(carId))
                val room = CarPrompt.room(checkNotNull(llm.state.value as? EngineState.Ready) { "no model is loaded" }, useWeb)
                val earlier = garage.observeMessages(id).first()
                val step = CarPrompt.stepOf(earlier, question)
                val asked = if (step != null) "${CarPrompt.jobOf(earlier, question).orEmpty()} ${NoteText.sentences(step).first()}" else CarPrompt.searchWords(question, earlier.lastOrNull { it.role == ChatRole.OWNER }?.text)
                if (CarPrompt.kind(question) == CarPrompt.Kind.JOB) {
                    explainJob(id, asked, question, useWeb)
                    return@launch
                }
                val history = CarPrompt.history(earlier, room.pairs, question)
                val words = language.resources()
                val specs = garage.observeSpecs(carId).first()
                val points = PointText(words, car.unit)
                val work = points.history(state.observeOutServices(carId).first(), asked)
                val open = conditions.observe(carId).first().open.map(points::line)
                val large = room.excerpt > SMALL_EXCERPT
                val told = learning.told(carId, asked).take(if (large) MAX_TOLD else MAX_TOLD / 2)
                val instructions = CarPrompt.instructions(
                    car,
                    specs,
                    garage.observeDocuments(carId).first(),
                    service.observeInspections(carId).first().firstOrNull()?.faults.orEmpty().filterNot { it.fixed }.map { it.description },
                    work, open, told,
                    learning.documents(carId, asked).entries.take(if (large) MAX_ABOUT else MAX_ABOUT / 2).associate { it.key to it.value },
                    language.current,
                    CarPrompt.asksForFact(question),
                    step != null,
                ) { words.getString(it.field.label) }
                val pages = garage.findPages(carId, asked, room.pages, room.pictures, room.excerpt)
                garage.addMessage(id, ChatRole.OWNER, question)
                val memory = learning.remember(car, question, answered = pages.isNotEmpty(), specs.filter { it.field.identifies }.map { it.value })
                val found = if (useWeb) searchWeb(car, question, room) else null
                // Without a web search, the rules from trainings take its place. A question for one value needs none.
                val rules = if (useWeb || CarPrompt.asksForFact(question)) emptyList() else learning.rules(carId, asked, if (large) 2 else 1)
                val looksAt = looksAt(pages, room.looksAt)
                val sentences = SentenceReader()
                var aloud = false
                val request = ChatRequest(
                    instructions, history, CarPrompt.question(question, pages, found?.pages ?: rules.takeIf { it.isNotEmpty() }, looksAt.map { it.first }, step, fromTraining = rules.isNotEmpty()),
                    pictures = looksAt.map { it.second }, limit = room.answer,
                )
                val check = ValueCheck(sources(car, specs, question, pages, found?.pages.orEmpty()) + work + open)
                suspend fun answer(request: ChatRequest) = llm.reply(request).collect { written ->
                    val it = check.mark(written, finished = false)
                    draft = it
                    if (!aloud && voice.readAloud.value && it.isNotBlank()) {
                        aloud = true
                        speaker.start(Speaker.NEW)
                    }
                    if (aloud) sentences.next(it, finished = false).forEach(speaker::add)
                }
                answer(request)
                // The old messages are what distracts a small model most.
                if (draft?.let(CarPrompt::saysNothing) == true) answer(request.copy(history = emptyList()))
                draft?.takeIf { it.isNotBlank() }?.let(check::mark)?.let { LessonText.honest(it, pages.size, rules, language.current) }?.let {
                    val cited = Learning.cited(it)
                    val web = found?.pages ?: rules.takeIf { cited.any { number -> number > pages.size } }.orEmpty()
                    val message = garage.addMessage(id, ChatRole.ASSISTANT, it.trim(), pages, web)
                    learning.helped(memory, cited.mapNotNull { number -> pages.getOrNull(number - 1) }.map { page -> page.document to page.page.number })
                    // The number of a web page follows after those of the documents.
                    if (found != null) garage.addPictures(carId, message, found.pictures.map { WebPicture(it.caption, it.pageUrl, it.jpeg, if (it.source > 0) pages.size + it.source else 0) })
                    if (aloud) {
                        sentences.next(it, finished = true).forEach(speaker::add)
                        speaker.rename(message)
                        speaker.finish()
                    }
                }
            } catch (e: CancellationException) {
                speaker.stop()
                throw e
            } catch (e: Exception) {
                speaker.stop()
                chatError = e
            } finally {
                draft = null
                guideStep = null
                searchingWeb = false
            }
        }
    }

    /** Answers with a job card: preparation, values of the manual, every step in detail, and the final checks. */
    private suspend fun explainJob(id: Long, asked: String, question: String, useWeb: Boolean) {
        garage.addMessage(id, ChatRole.OWNER, question)
        val material = try {
            guide.gather(carId, asked, question, Procedures.of(asked), useWeb) { searchingWeb = true }
        } finally {
            searchingWeb = false
        }
        webFailed = material.webFailed != null
        val secrets = material.specs.filter { it.field.identifies }.map { it.value }
        val memory = learning.remember(material.car, question, answered = material.pages.isNotEmpty(), secrets)
        val headings = JobCard.Headings.of(language.resources())
        val room = CarPrompt.room(checkNotNull(llm.state.value as? EngineState.Ready) { "no model is loaded" }, useWeb)
        val seen = looksAt(material.pages, room.looksAt).map { it.second }
        val card = guide.write(material, seen) { card, done, all ->
            guideStep = done to all
            // A table alone looks like an answer that says nothing.
            if (card.steps.isNotEmpty() || card.tools.isNotEmpty()) draft = card.markdown(headings, finished = false)
        }
        if (card.steps.isEmpty()) return
        val answer = card.markdown(headings)
        val cited = Learning.cited(answer)
        val web = material.web?.pages.orEmpty().takeUnless { material.fromTraining && cited.none { it > material.pages.size } }.orEmpty()
        val message = garage.addMessage(id, ChatRole.ASSISTANT, answer, material.pages, web)
        learning.helped(memory, cited.mapNotNull { material.pages.getOrNull(it - 1) }.map { it.document to it.page.number })
        material.web?.let { found -> garage.addPictures(carId, message, found.pictures.map { WebPicture(it.caption, it.pageUrl, it.jpeg, if (it.source > 0) material.pages.size + it.source else 0) }) }
        if (voice.readAloud.value) speaker.read(message, answer)
    }

    /** The principle drawings for the steps of a card, by the number of the step from 0. */
    suspend fun schematics(card: JobCard): Map<Int, StepSchematic> = withContext(Dispatchers.Default) { schematics.of(card) }

    /** The drawings of the owner's manual for the steps of a card. */
    suspend fun figures(card: JobCard, pages: List<ShownPage>): Map<Int, List<StepFigures.Figure>> = stepFigures.of(card.steps, pages)

    /** The pages with drawings that a model with eyes gets to see, with their numbers. */
    private suspend fun looksAt(pages: List<FoundPage>, limit: Int): List<Pair<Int, ByteArray>> = withContext(Dispatchers.IO) {
        pages.withIndex().filter { it.value.page.hasPicture }.take(limit).mapNotNull { (index, it) ->
            pictures.load(it.document, it.page.number, LOOK_WIDTH)?.let { bitmap -> index + 1 to DocumentStudy.jpeg(bitmap) }
        }
    }

    /** Everything a value in the answer may come from. */
    private fun sources(car: Car, specs: List<CarSpec>, question: String, pages: List<FoundPage>, web: List<WebPage>): List<String> =
        pages.map { it.excerpt } + web.map { it.excerpt } + specs.map { it.value } + car.engine + car.description + question

    /** Only the make, model, year and the question leave the phone. Without a connection the answer uses the documents. */
    private suspend fun searchWeb(car: Car, question: String, room: CarPrompt.Room): WebFindings {
        searchingWeb = true
        return try {
            web.readWithPictures(query = webQuery(car, question), topic = question, pages = room.webPages, excerpt = room.webExcerpt)
        } catch (e: IOException) {
            Log.w("CarViewModel", "Web research failed", e)
            webFailed = true
            WebFindings(emptyList(), emptyList())
        } finally {
            searchingWeb = false
        }
    }

    /** The owner opened a page under an answer. The next answer to such a question looks there first. */
    fun opened(shown: ShownPage) {
        val question = messages.value.lastOrNull { it.role == ChatRole.OWNER && it.id < shown.messageId }?.text ?: return
        viewModelScope.launch { learning.opened(carId, question, shown.document, shown.page) }
    }

    fun stop() {
        answering?.cancel()
        speaker.stop()
    }

    /** Listens to a question. [onText] gets it when the owner stops speaking. */
    fun listen(onText: (String) -> Unit) {
        listenProblem = null
        speaker.stop() // Or the microphone hears the answer.
        val names = car.value?.let { listOf(it.name, it.make, it.model) }.orEmpty().filter { it.isNotBlank() }
        listener.start(voice.onlineAllowed, names, onText = { voice.usedMicrophone(); onText(it) }, onProblem = { listenProblem = it })
    }

    fun allowOnline(onText: (String) -> Unit) {
        voice.onlineAllowed = true
        listen(onText)
    }

    fun askForOnline() {
        listenProblem = ListenProblem.NeedsOnline
    }

    fun finishListening() = listener.finish()

    fun cancelListening() = listener.cancel()

    fun forgetListenProblem() {
        listenProblem = null
    }

    fun setReadAloud(on: Boolean) {
        voice.setReadAloud(on)
        if (!on) speaker.stop()
    }

    fun read(message: ChatMessage) = speaker.read(message.id, message.text)

    fun stopReading() = speaker.stop()

    fun forgetSpeakerProblem() = speaker.forgetProblem()

    fun remindLater() {
        modelReminder.value?.let(updates::later)
    }

    override fun onCleared() {
        listener.cancel()
        speaker.stop()
    }

    private companion object {
        const val NEW = 0L
        const val MAX_TITLE = 60

        /** A model with little room gets shorter excerpts, and less of what was learned. */
        const val SMALL_EXCERPT = 1_000
        const val MAX_TOLD = 6
        const val MAX_ABOUT = 6

        /** Enough to read the labels of a drawing. */
        const val LOOK_WIDTH = 1024
    }
}
