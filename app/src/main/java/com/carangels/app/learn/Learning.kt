package com.carangels.app.learn

import com.carangels.app.data.Asked
import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentPage
import com.carangels.app.data.LearnDao
import com.carangels.app.data.Lesson
import com.carangels.app.data.LessonKind
import com.carangels.app.data.PageSearch
import com.carangels.app.data.WebPage
import java.time.Instant
import java.time.ZoneId

/**
 * What the assistant has learned, and how it changes the next answer. Learned things only steer: they put better pages
 * first and add rules of the trade with their source. Values still come from the owner's documents.
 *
 * @param loaded the file name of the model in use, or null without one
 */
class Learning(private val dao: LearnDao, private val loaded: () -> String?) {
    private val model get() = loaded().orEmpty()

    /** Makes pages count more or less for one question. */
    class Weights(private val pages: Map<Pair<String, Int>, Double>, private val documents: Set<String>) {
        fun of(page: DocumentPage): Double = (pages[page.documentId to page.number] ?: 1.0) * if (page.documentId in documents) RIGHT_DOCUMENT else 1.0

        companion object {
            val NONE = Weights(emptyMap(), emptySet())
        }
    }

    suspend fun weights(carId: String, message: String): Weights {
        val question = LessonText.asking(message)
        val search = PageSearch.forQuestion(question)
        if (search.isEmpty) return Weights.NONE
        val pages = mutableMapOf<Pair<String, Int>, Double>()
        val topic = Curriculum.keyOf(question)
        if (topic.isNotEmpty() && model.isNotEmpty()) dao.advice(carId, model, topic).forEach { pages[it.documentId to it.page] = if (it.fits) FITS else DOES_NOT_FIT }
        val alike = dao.asked(carId).filter { LessonText.isAlike(search, it.text) }.take(MAX_ALIKE).map { it.id }
        if (alike.isNotEmpty()) {
            dao.usefulPages(alike).groupBy { it.documentId to it.page }.forEach { (page, all) ->
                pages.merge(page, 1 + HELPED * all.sumOf { it.times }.coerceAtMost(MAX_TIMES), Double::times)
            }
        }
        return Weights(pages, about(carId, search).keys)
    }

    /** What the model noted about the documents that fit the question, by document id. */
    suspend fun documents(carId: String, question: String): Map<String, String> = about(carId, PageSearch.forQuestion(question))

    private suspend fun about(carId: String, search: PageSearch): Map<String, String> {
        if (search.isEmpty || model.isEmpty()) return emptyMap()
        return dao.cards(carId, model).map { it to search.matches(it.text) }.filter { it.second * 2 > search.size }
            .sortedByDescending { it.second }.take(MAX_DOCUMENTS).associate { it.first.documentId to it.first.text }
    }

    /** Rules from trainings that belong to the question, as the web pages they come from. */
    suspend fun rules(carId: String, message: String, limit: Int = 2): List<WebPage> {
        val question = LessonText.asking(message)
        val search = PageSearch.forQuestion(question)
        if (search.isEmpty || model.isEmpty()) return emptyList()
        val topic = Curriculum.keyOf(question)
        class Fit(val lesson: Lesson, val isSubject: Boolean, val matches: Int) {
            val score = matches.toDouble() / search.size + (if (isSubject) 0.5 else 0.0) + if (lesson.carId != null) 0.2 else 0.0
        }
        val all = dao.lessons(LessonKind.WEB, carId, model).map { Fit(it, topic.isNotEmpty() && it.topic == topic, search.matches("${Curriculum.of(it.topic)?.name.orEmpty()} ${it.text}")) }
        // "Engine oil" is in many rules. One about another subject has to fit better than those about the subject itself.
        val best = all.filter { it.isSubject }.maxOfOrNull { it.matches } ?: 0
        return all.filter { it.isSubject || it.matches > best && it.matches >= 2 && it.matches * 2 >= search.size }.sortedByDescending { it.score }
            .map { it.lesson }.distinctBy { it.url }.take(limit).map { WebPage(it.title, it.url.orEmpty(), it.text) }
    }

    /** What the owner said about the car: first what fits the question, then the latest. */
    suspend fun told(carId: String, question: String): List<String> {
        val search = PageSearch.forQuestion(question)
        // With the date, because "last week" means nothing later.
        val all = dao.lessons(LessonKind.OWNER, carId, model).map { "${it.text} (said on ${Instant.ofEpochMilli(it.learnedAt).atZone(ZoneId.systemDefault()).toLocalDate()})" }
        val fitting = all.map { it to search.matches(it) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        return (fitting.take(MAX_FITTING) + all.take(MAX_LATEST)).distinct()
    }

    /** Remembers a question and what the owner said with it. Returns its id for [helped]. */
    suspend fun remember(car: Car, question: String, answered: Boolean, secrets: List<String>): Long {
        val known = dao.lessons(LessonKind.OWNER, car.id, model).map { it.text }.toSet()
        val now = System.currentTimeMillis()
        val told = LessonText.told(question, car, secrets).filterNot { it in known }
        if (told.isNotEmpty()) dao.addLessons(told.map { Lesson(kind = LessonKind.OWNER, model = null, carId = car.id, topic = "", title = "", url = null, text = it, learnedAt = now) })
        return dao.addAsked(Asked(carId = car.id, text = question.take(MAX_QUESTION), topic = Curriculum.keyOf(LessonText.asking(question)), answered = answered, askedAt = now), KEPT_QUESTIONS)
    }

    /** The owner opened a page under the answer to [question], so it was worth a look. */
    suspend fun opened(carId: String, question: String, document: CarDocument, page: Int) {
        val asked = dao.asked(carId).find { it.text == question.take(MAX_QUESTION) } ?: return
        helped(asked.id, listOf(document to page))
    }

    /** An answer cited these pages, or the owner opened them. */
    suspend fun helped(askedId: Long, pages: List<Pair<CarDocument, Int>>) = pages.forEach { (document, page) -> dao.addUseful(askedId, document.id, page) }

    companion object {
        private const val FITS = 1.35
        private const val DOES_NOT_FIT = 0.8
        private const val HELPED = 0.08
        private const val MAX_TIMES = 4
        private const val RIGHT_DOCUMENT = 1.15
        private const val MAX_ALIKE = 20
        private const val MAX_DOCUMENTS = 8
        private const val MAX_FITTING = 4
        private const val MAX_LATEST = 2
        private const val MAX_QUESTION = 300
        private const val KEPT_QUESTIONS = 300

        /** The pages that [answer] cites, by their numbers from 1. */
        fun cited(answer: String): Set<Int> = Regex("""\[(\d+(?:\s?,\s?\d+)*)]""").findAll(answer).flatMap { it.groupValues[1].split(',') }.mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
}
