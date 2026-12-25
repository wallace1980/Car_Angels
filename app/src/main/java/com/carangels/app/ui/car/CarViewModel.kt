package com.carangels.app.ui.car

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.CarPrompt
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.ChatRole
import com.carangels.app.data.DocumentLimitException
import com.carangels.app.data.SpecField
import com.carangels.app.data.WebPage
import com.carangels.app.data.WebSite
import com.carangels.app.web.WebFetcher
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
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

/** Everything about a single car. The id is fixed for the life of the screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class CarViewModel(
    private val carId: String,
    container: AppContainer,
    private val specLabel: (SpecField) -> String,
) : ViewModel() {
    private val garage = container.garage
    private val llm = container.llm
    private val web = container.web
    private val service = container.service

    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val car = garage.observeCar(carId).stateIn(viewModelScope, sharing, null)
    val documents = garage.observeDocuments(carId).stateIn(viewModelScope, sharing, null)
    val pictures = container.pictures
    val engine = llm.state

    val webSites = garage.observeWebSites(carId).stateIn(viewModelScope, sharing, emptyList())
    val scans = container.siteScanner.states
    val scansLeft = container.store.siteScans
    private val scanner = container.siteScanner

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

    /** The web switch of a conversation that is not stored yet. */
    var newUsesWeb by mutableStateOf(false)
        private set

    var importing by mutableStateOf(false)
        private set
    var importErrors by mutableStateOf(emptyList<String>())
        private set
    var limitReached by mutableStateOf(false)
        private set

    /** The answer being written, or null when the assistant is not working. */
    var draft by mutableStateOf<String?>(null)
        private set
    var searchingWeb by mutableStateOf(false)
        private set
    var webFailed by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    private var answering: Job? = null

    init {
        // Bring back the model used last time.
        val last = container.models.models.value.find { it.name == container.aiSettings.lastModel }
        if (last != null && llm.state.value == EngineState.Idle) {
            viewModelScope.launch { llm.load(last, container.aiSettings.choice) }
        }
    }

    fun file(document: CarDocument): File = garage.documentFile(document)

    fun addDocuments(sources: List<Uri>) {
        viewModelScope.launch {
            importing = true
            limitReached = false
            val errors = mutableListOf<String>()
            for (source in sources) {
                try {
                    garage.addDocument(carId, source)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: DocumentLimitException) {
                    limitReached = true
                    break
                } catch (e: Exception) { // Other apps supply these files and can fail in any way.
                    errors += e.message ?: e.toString()
                }
            }
            importErrors = errors
            importing = false
        }
    }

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

    fun startNewConversation() {
        stop()
        newUsesWeb = false
        chatError = null
        choice.value = NEW
    }

    fun openConversation(id: Long) {
        if (conversation.value?.id == id) return
        stop()
        chatError = null
        choice.value = id
    }

    fun deleteConversation(id: Long) {
        if (conversation.value?.id == id) stop()
        viewModelScope.launch { garage.deleteConversation(id) }
    }

    fun setUseWeb(on: Boolean) {
        val current = conversation.value
        if (current == null) newUsesWeb = on else viewModelScope.launch { garage.setUseWeb(current.id, on) }
    }

    fun ask(question: String) {
        if (draft != null) return
        draft = ""
        chatError = null
        webFailed = false
        answering = viewModelScope.launch {
            try {
                val current = conversation.value
                val useWeb = current?.useWeb ?: newUsesWeb
                val id = current?.id ?: garage.startConversation(carId, question.take(MAX_TITLE), useWeb).also { choice.value = it }

                val car = checkNotNull(garage.car(carId))
                // Web pages need room in the model's memory, so fewer old messages and document pages fit.
                val history = CarPrompt.history(garage.observeMessages(id).first(), pairs = if (useWeb) 1 else 2)
                val instructions = CarPrompt.instructions(
                    car,
                    garage.observeSpecs(carId).first(),
                    garage.observeDocuments(carId).first(),
                    service.observeInspections(carId).first().firstOrNull()?.faults.orEmpty().filterNot { it.fixed }.map { it.description },
                ) { specLabel(it.field) }
                val pages = if (useWeb) garage.findPages(carId, question, forText = 2, extraPictures = 1) else garage.findPages(carId, question)
                garage.addMessage(id, ChatRole.OWNER, question)
                val found = if (useWeb) searchWeb(car, question) else null
                llm.reply(ChatRequest(instructions, history, CarPrompt.question(question, pages, found))).collect { draft = it }
                draft?.takeIf { it.isNotBlank() }?.let {
                    garage.addMessage(id, ChatRole.ASSISTANT, it.trim(), pages, found.orEmpty())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                chatError = e.message ?: e.toString()
            } finally {
                draft = null
                searchingWeb = false
            }
        }
    }

    /** Only the make, model, year and the question leave the phone. Without a connection the answer uses the documents. */
    private suspend fun searchWeb(car: Car, question: String): List<WebPage> {
        searchingWeb = true
        return try {
            web.read(query = "${car.identity} $question".trim(), topic = question)
        } catch (e: IOException) {
            Log.w("CarViewModel", "Web research failed", e)
            webFailed = true
            emptyList()
        } finally {
            searchingWeb = false
        }
    }

    fun stop() {
        answering?.cancel()
    }

    private companion object {
        const val NEW = 0L
        const val MAX_TITLE = 60
    }
}
