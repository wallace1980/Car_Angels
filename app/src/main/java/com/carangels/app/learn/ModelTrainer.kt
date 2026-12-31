package com.carangels.app.learn

import android.os.SystemClock
import android.util.Log
import com.carangels.app.LanguageSetting
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.InterruptedByOwner
import com.carangels.app.ai.LlmEngine
import com.carangels.app.data.Car
import com.carangels.app.data.FoundPage
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.LearnDao
import com.carangels.app.data.Lesson
import com.carangels.app.data.LessonKind
import com.carangels.app.data.PageAdvice
import com.carangels.app.data.Store
import com.carangels.app.data.TrainedTopic
import com.carangels.app.data.Training
import com.carangels.app.data.WebPage
import com.carangels.app.web.WebResearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Trains a downloaded model for the work on cars, for two minutes at most.
 *
 * The weights of a model cannot be changed on a phone. Instead the model goes through one subject after another. It
 * judges which pages of the owner's documents really describe a job, and notes the rules that a repair page on the web
 * gives. Both are kept for this model and used in its later answers, and every training goes on where the last one
 * stopped.
 */
class ModelTrainer(
    private val garage: GarageRepository,
    private val dao: LearnDao,
    private val web: WebResearch,
    private val llm: LlmEngine,
    private val language: LanguageSetting,
    private val store: Store,
    private val scope: CoroutineScope,
) {
    /** What was done so far. Only the work itself changes it. */
    data class Counts(val topics: Int = 0, val pages: Int = 0, val webPages: Int = 0, val rules: Int = 0) {
        val isNothing get() = pages == 0 && rules == 0
    }

    sealed interface State {
        data object Idle : State

        /** @param since on the clock of [SystemClock.elapsedRealtime] */
        data class Running(val model: String, val since: Long, val topic: String?, val counts: Counts) : State

        /** @param webFailed the web did not answer, so only the documents were used */
        data class Done(val model: String, val counts: Counts, val webFailed: Boolean) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Other work in the background makes room while this is true. */
    val running = state.map { it is State.Running }
    private var job: Job? = null

    /** Does nothing without a model, during a training, or when no training is left. */
    @Synchronized fun start() {
        val model = (llm.state.value as? EngineState.Ready)?.model ?: return
        if (job?.isActive == true || !store.canTrain) return
        _state.value = State.Running(model, SystemClock.elapsedRealtime(), null, Counts())
        job = scope.launch(Dispatchers.IO) { train(model) }
    }

    /** Ends early and keeps what was learned. */
    fun stop() {
        work?.cancel()
    }

    fun clearResult() = _state.update { if (it is State.Done) State.Idle else it }

    @Volatile private var work: Job? = null
    @Volatile private var webFailed = false

    private suspend fun train(model: String) {
        webFailed = false
        val end = SystemClock.elapsedRealtime() + LIMIT_MS
        // On its own, because a slow website must not keep the owner waiting beyond the two minutes.
        val work = scope.launch(Dispatchers.IO) {
            try {
                study(model, end)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // The model or a file can fail. What was learned before counts.
                Log.w(TAG, "Training stopped", e)
            }
        }
        this.work = work
        withTimeoutOrNull(LIMIT_MS) { work.join() }
        work.cancel()
        val counts = (_state.value as? State.Running)?.counts ?: Counts()
        if (!counts.isNothing) {
            dao.addTraining(Training(model = model, finishedAt = System.currentTimeMillis(), topics = counts.topics, pages = counts.pages, webPages = counts.webPages, rules = counts.rules))
            store.useTraining()
        }
        _state.value = State.Done(model, counts, webFailed)
        Log.i(TAG, "Trained $model: $counts, web failed $webFailed, ${LIMIT_MS - (end - SystemClock.elapsedRealtime())} ms")
    }

    /** What one subject needs, fetched while the model still works on the one before. */
    private class Material(val topic: Topic, val round: Int, val pages: List<Pair<Car, List<FoundPage>>>, val webPage: WebPage?, val webCar: Car?) {
        val isEmpty get() = pages.isEmpty() && webPage == null
    }

    private suspend fun study(model: String, end: Long) = coroutineScope {
        val known = dao.topics(model).associate { it.topic to it.rounds }
        val plan = Curriculum.plan(dao.topics(model), dao.lastAsked(LAST_QUESTIONS))
        val cars = garage.observeCars().first().map { it.car }
        val ready = Channel<Material>(capacity = 1)
        val fetching = launch {
            for ((index, topic) in plan.withIndex()) ready.send(gather(model, topic, known[topic.key] ?: 0, cars, index))
            ready.close()
        }
        var longest = 0L
        for (material in ready) {
            val started = SystemClock.elapsedRealtime()
            // A subject that cannot be finished is left for the next training.
            if (end - started < longest * 0.6 || end - started < LEAST_MS) break
            if (material.isEmpty) {
                // Without a connection it waits for a training that has one. Else the next round searches in another way.
                if (!webFailed) dao.saveTopic(TrainedTopic(model, material.topic.key, material.round + 1, System.currentTimeMillis()))
                continue
            }
            change { it.copy(topic = material.topic.key) }
            for ((car, pages) in material.pages) judge(model, material.topic, car, pages)
            material.webPage?.let { learn(model, material, it) }
            dao.saveTopic(TrainedTopic(model, material.topic.key, material.round + 1, System.currentTimeMillis()))
            count { it.copy(topics = it.topics + 1) }
            longest = maxOf(longest, SystemClock.elapsedRealtime() - started)
        }
        fetching.cancel()
    }

    private suspend fun gather(model: String, topic: Topic, round: Int, cars: List<Car>, index: Int): Material = coroutineScope {
        val lookup = Curriculum.lookup(topic, round, cars)
        val found = async { if (webFailed) null else search(model, topic, lookup) }
        val pages = cars.indices.map { cars[(it + index) % cars.size] }.map { car -> car to fresh(model, topic, car) }.filter { it.second.size > 1 }.take(CARS_AT_ONCE)
        Material(topic, round, pages, found.await(), lookup.car)
    }

    /** The best pages of a car for the subject that this model has not judged yet. */
    private suspend fun fresh(model: String, topic: Topic, car: Car): List<FoundPage> {
        val judged = dao.advice(car.id, model, topic.key).map { it.documentId to it.page }.toSet()
        return garage.findPages(car.id, "${topic.name} ${topic.settings}", forText = judged.size.coerceAtMost(MOST_JUDGED) + PAGES_AT_ONCE, extraPictures = 0, excerpt = PAGE_EXCERPT)
            .filterNot { it.document.id to it.page.number in judged }.take(PAGES_AT_ONCE)
            .map { it.copy(excerpt = it.excerpt.take(PAGE_EXCERPT)) }
    }

    private suspend fun search(model: String, topic: Topic, lookup: Curriculum.Lookup): WebPage? = try {
        web.read(lookup.query, "${topic.name} ${topic.settings}", pages = 3, excerpt = WEB_EXCERPT).firstOrNull { !dao.knowsPage(model, it.url, topic.key) }
    } catch (e: IOException) {
        Log.w(TAG, "No web for the training: ${e.message}")
        webFailed = true
        null
    }

    private suspend fun judge(model: String, topic: Topic, car: Car, pages: List<FoundPage>) {
        val fitting = LessonText.judged(ask(LessonText.JUDGE, LessonText.judge(topic, pages), limit = 16), pages.size) ?: return
        dao.saveAdvice(pages.mapIndexed { index, it -> PageAdvice(model, topic.key, it.document.id, it.page.number, car.id, index + 1 in fitting) })
        count { it.copy(pages = it.pages + pages.size) }
    }

    private suspend fun learn(model: String, material: Material, page: WebPage) {
        val spoken = language.current
        val rules = LessonText.readRules(ask(LessonText.teach(spoken), LessonText.rules(material.topic, page.excerpt), limit = 170), page.excerpt, spoken)
        count { it.copy(webPages = it.webPages + 1) }
        if (rules.isEmpty()) return
        dao.addLessons(listOf(Lesson(kind = LessonKind.WEB, model = model, carId = material.webCar?.id, topic = material.topic.key, title = page.title, url = page.url, text = rules.joinToString(" "), learnedAt = System.currentTimeMillis())))
        count { it.copy(rules = it.rules + rules.size) }
    }

    /** A question of the owner goes first, also during a training. */
    private suspend fun ask(instructions: String, question: String, limit: Int): String {
        while (true) {
            try {
                return llm.reply(ChatRequest(instructions, emptyList(), question, limit = limit, background = true)).lastOrNull().orEmpty()
            } catch (_: InterruptedByOwner) {
                delay(1_000)
            }
        }
    }

    private fun change(new: (State.Running) -> State.Running) = _state.update { if (it is State.Running) new(it) else it }

    private fun count(new: (Counts) -> Counts) = change { it.copy(counts = new(it.counts)) }

    companion object {
        private const val TAG = "ModelTrainer"

        /** The longest a training takes. */
        const val LIMIT_MS = 120_000L

        /** No model reads a page in less. */
        private const val LEAST_MS = 4_000L
        private const val LAST_QUESTIONS = 40
        private const val PAGES_AT_ONCE = 4
        private const val MOST_JUDGED = 12
        private const val CARS_AT_ONCE = 2
        private const val PAGE_EXCERPT = 380
        private const val WEB_EXCERPT = 1_100
    }
}
