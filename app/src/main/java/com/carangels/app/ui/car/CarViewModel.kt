package com.carangels.app.ui.car

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.CarPrompt
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.data.CarDocument
import com.carangels.app.data.ChatRole
import com.carangels.app.data.DocumentLimitException
import com.carangels.app.data.SpecField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Everything about a single car. The id is fixed for the life of the screen. */
class CarViewModel(
    private val carId: String,
    container: AppContainer,
    private val specLabel: (SpecField) -> String,
) : ViewModel() {
    private val garage = container.garage
    private val llm = container.llm

    private val sharing = SharingStarted.WhileSubscribed(5_000)
    val car = garage.observeCar(carId).stateIn(viewModelScope, sharing, null)
    val documents = garage.observeDocuments(carId).stateIn(viewModelScope, sharing, null)
    val shownPages = garage.observeShownPages(carId).stateIn(viewModelScope, sharing, emptyList())
    val pictures = container.pictures
    val messages = garage.observeMessages(carId).stateIn(viewModelScope, sharing, emptyList())
    val engine = llm.state

    var importing by mutableStateOf(false)
        private set
    var importErrors by mutableStateOf(emptyList<String>())
        private set
    var limitReached by mutableStateOf(false)
        private set

    /** The answer being written, or null when the assistant is not working. */
    var draft by mutableStateOf<String?>(null)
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

    fun ask(question: String) {
        if (draft != null) return
        draft = ""
        chatError = null
        answering = viewModelScope.launch {
            try {
                val car = checkNotNull(garage.car(carId))
                val history = CarPrompt.history(garage.observeMessages(carId).first())
                val instructions = CarPrompt.instructions(
                    car,
                    garage.observeSpecs(carId).first(),
                    garage.observeDocuments(carId).first(),
                ) { specLabel(it.field) }
                val pages = garage.findPages(carId, question)
                garage.addMessage(carId, ChatRole.OWNER, question)
                llm.reply(ChatRequest(instructions, history, CarPrompt.question(question, pages))).collect { draft = it }
                draft?.takeIf { it.isNotBlank() }?.let { garage.addMessage(carId, ChatRole.ASSISTANT, it.trim(), pages) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                chatError = e.message ?: e.toString()
            } finally {
                draft = null
            }
        }
    }

    fun stop() {
        answering?.cancel()
    }
}
