package com.carangels.app.learn

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.carangels.app.LanguageSetting
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.DeviceProbe
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.InterruptedByOwner
import com.carangels.app.ai.LlmEngine
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentCard
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.DocumentStudy
import com.carangels.app.data.GarageDao
import com.carangels.app.data.LearnDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Takes the documents of a car into account for a new model. The text of the pages serves every model, but each model
 * notes for itself what a document is good for, and one that can see looks at the photos and videos again.
 *
 * Works in the background, makes room for the owner's questions, and goes on after the app was closed. Documents that
 * are added later follow by themselves.
 */
class DocumentRefresh(
    context: Context,
    private val documents: GarageDao,
    private val dao: LearnDao,
    private val study: DocumentStudy,
    private val llm: LlmEngine,
    private val probe: DeviceProbe,
    private val language: LanguageSetting,
) {
    private val prefs = context.getSharedPreferences("refresh", Context.MODE_PRIVATE)
    private val _wanted = MutableStateFlow(prefs.getStringSet(WANTED, null).orEmpty().toSet())

    /** The document in work, or null. */
    private val _current = MutableStateFlow<CarDocument?>(null)
    val current: StateFlow<CarDocument?> = _current.asStateFlow()

    private val model: Flow<EngineState.Ready?> = llm.state.map { it as? EngineState.Ready }.distinctUntilChanged()

    /**
     * @param model the loaded one
     * @param known how many documents it has taken into account
     * @param wanted the owner asked for it, so it goes on until all are done
     */
    data class Status(val model: String, val known: Int, val wanted: Boolean)

    /** Null without a model. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(carId: String): Flow<Status?> = model.flatMapLatest { ready ->
        if (ready == null) flowOf(null)
        else combine(dao.observeCardCount(carId, ready.model), _wanted) { known, wanted -> Status(ready.model, known, key(ready.model, carId) in wanted) }
    }

    /** @param again true to start over with documents this model knows already */
    suspend fun refresh(carId: String, again: Boolean) = withContext(Dispatchers.IO) {
        val name = (llm.state.value as? EngineState.Ready)?.model ?: return@withContext
        if (again) dao.deleteCards(carId, name)
        documents.readFailedAgain(carId)
        want { it + key(name, carId) }
    }

    fun stop(carId: String) {
        val name = (llm.state.value as? EngineState.Ready)?.model ?: return
        want { it - key(name, carId) }
    }

    private fun want(change: (Set<String>) -> Set<String>) {
        _wanted.update(change)
        prefs.edit { putStringSet(WANTED, _wanted.value) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope, paused: Flow<Boolean>) {
        scope.launch(Dispatchers.IO) {
            combine(model, _wanted, paused.distinctUntilChanged()) { ready, wanted, wait -> if (ready == null || wait) null else ready to wanted.filter { it.startsWith("${ready.model}|") }.map { it.substringAfterLast('|') } }
                .distinctUntilChanged()
                .flatMapLatest { work -> if (work == null || work.second.isEmpty()) flowOf(null) else dao.observeNextWithoutCard(work.second, work.first.model).map { next -> next?.let { work.first to it } } }
                .distinctUntilChanged { old, new -> old?.first == new?.first && old?.second?.id == new?.second?.id }
                .collectLatest { if (it != null) take(it.first, it.second) }
        }
    }

    private suspend fun take(ready: EngineState.Ready, document: CarDocument) {
        _current.value = document
        try {
            while (probe.profile().hot) delay(COOL_DOWN_MS)
            if (document.kind != DocumentKind.PDF && ready.senses) study.lookAgain(document.id)
            val text = describe(document)
            // Deleted meanwhile.
            if (documents.document(document.id) == null) return
            dao.saveCard(DocumentCard(document.id, ready.model, document.carId, text, System.currentTimeMillis()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // One document that fails must not keep the others waiting.
            Log.w(TAG, "Could not take a document into account", e)
            if (documents.document(document.id) != null) dao.saveCard(DocumentCard(document.id, ready.model, document.carId, "", System.currentTimeMillis()))
        } finally {
            _current.value = null
        }
    }

    private suspend fun describe(document: CarDocument): String {
        val first = documents.pagesAfter(document.id, 0, FIRST_PAGES)
        val middle = if (document.pageCount > FIRST_PAGES * 3) documents.pagesAfter(document.id, document.pageCount / 2, 1) else emptyList()
        val sample = LessonText.sample(document, first + middle)
        while (true) {
            try {
                val answer = llm.reply(ChatRequest(LessonText.LIBRARIAN, emptyList(), LessonText.describe(document, sample, language.current), limit = 90, background = true)).lastOrNull().orEmpty()
                return LessonText.readDescription(answer, document, sample, language.current)
            } catch (_: InterruptedByOwner) {
                delay(3_000)
            }
        }
    }

    private companion object {
        const val TAG = "DocumentRefresh"
        const val WANTED = "wanted"
        const val FIRST_PAGES = 3
        const val COOL_DOWN_MS = 20_000L

        fun key(model: String, carId: String) = "$model|$carId"
    }
}
