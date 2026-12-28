package com.carangels.app.guide

import android.util.Log
import com.carangels.app.AppLanguage
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import com.carangels.app.ai.ChatRequest
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.InferencePlanner
import com.carangels.app.ai.InterruptedByOwner
import com.carangels.app.ai.LlmEngine
import com.carangels.app.data.Car
import com.carangels.app.data.CarSpec
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.FoundPage
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.PageSearch
import com.carangels.app.data.VideoReader
import com.carangels.app.notes.ManualValues
import com.carangels.app.notes.NoteRow
import com.carangels.app.notes.NoteText
import com.carangels.app.notes.StepAction
import com.carangels.app.notes.ValueCheck
import com.carangels.app.service.CarJob
import com.carangels.app.web.WebFindings
import com.carangels.app.web.WebResearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.ln

/**
 * Everything a job card is written from.
 *
 * @param job its name, in any language
 * @param question what the owner asked, or empty for a service of the timetable
 * @param webFailed the web was asked and did not answer
 */
class JobMaterial(
    val car: Car, val specs: List<CarSpec>, val job: String, val question: String, val procedure: Procedure,
    val pages: List<FoundPage>, val web: WebFindings?, val webFailed: Throwable?,
)

/** Writes job cards: how one job is done on one car, step by step, with the values of its manual. */
class JobGuide(
    private val garage: GarageRepository,
    private val web: WebResearch,
    private val llm: LlmEngine,
    private val language: LanguageSetting,
    private val texts: ProcedureTexts,
) {
    /** @param excerpts characters of each page, see [GarageRepository.findJobPages] */
    private class Room(val work: Int, val values: Int, val excerpts: List<Int>, val webPages: Int, val webExcerpt: Int)

    private fun room(useWeb: Boolean): Room {
        val ready = checkNotNull(llm.state.value as? EngineState.Ready) { "no model is loaded" }
        return when {
            ready.context >= InferencePlanner.LARGE_CONTEXT -> if (useWeb) Room(3, 2, listOf(2400, 1500, 900), 3, 900) else Room(3, 2, listOf(2800, 1800, 1100), 0, 0)
            useWeb -> Room(2, 1, listOf(1400, 700, 500), 2, 550)
            else -> Room(2, 1, listOf(1800, 900, 600), 0, 0)
        }
    }

    /**
     * Finds the pages for a job. Only the make, model and year of the car and the name of the job leave the phone, and
     * only when [useWeb] is on.
     */
    suspend fun gather(carId: String, job: String, question: String, procedure: Procedure?, useWeb: Boolean, onWeb: () -> Unit = {}): JobMaterial {
        val car = checkNotNull(garage.car(carId))
        val chosen = procedure ?: Procedures.general(job)
        val room = room(useWeb)
        val words = "$job ${chosen.name}"
        val pages = garage.findJobPages(carId, words, chosen.settings, room.work, room.values, room.excerpts).filterNot { isAboutAnother(it.page.text, words) }
        var failure: Throwable? = null
        val found = if (!useWeb) null else try {
            onWeb()
            // Repair pages are mostly in English, so its name in that language finds more.
            val query = "${car.identity} ${question.ifEmpty { chosen.name.ifEmpty { job } }} ${if (question.isEmpty()) "how to step by step torque" else ""}".trim()
            web.readWithPictures(query, topic = "$words ${chosen.settings}", pages = room.webPages, excerpt = room.webExcerpt)
        } catch (e: IOException) {
            Log.w(TAG, "Web research failed", e)
            failure = e
            WebFindings(emptyList(), emptyList())
        }
        return JobMaterial(car, garage.observeSpecs(carId).first(), job, question, chosen, pages, found, failure)
    }

    /**
     * Writes the card. The library makes it complete at once, and the model adds what the pages say about this car.
     *
     * @param pictures of the pages, for a model that can see
     * @param background true when nobody waits for it. Questions of the owner then go first.
     * @param onDraft gets the card as it grows, and how many of its parts are done
     */
    suspend fun write(material: JobMaterial, pictures: List<ByteArray> = emptyList(), background: Boolean = false, onDraft: (JobCard, done: Int, all: Int) -> Unit): JobCard =
        adapt(Work(material, room(material.web != null), language.current, texts.of(material.procedure, language.current), pictures, background, onDraft))

    private inner class Work(
        val material: JobMaterial, val room: Room, val language: AppLanguage, val wording: Wording, val pictures: List<ByteArray>, val background: Boolean,
        val onDraft: (JobCard, done: Int, all: Int) -> Unit,
    ) {
        val pages = texts(material)
        val check = ValueCheck(sources(material) + wording.text)
        val instructions = GuideText.instructions(language)

        suspend fun ask(question: String, seen: Boolean): String = ask(instructions, question, if (seen) pictures else emptyList(), background)
    }

    private suspend fun adapt(work: Work): JobCard {
        val wording = work.wording
        val isGeneral = work.material.procedure.isGeneral
        val title = wording.name.ifEmpty { work.material.job.trim().trimEnd('?', '.', '!').trim().take(MAX_TITLE) }
        var card = JobCard(title, wording.safety, wording.tools, wording.parts, values(work.material), wording.stages, wording.checks, isGeneral)
        if (work.pages.isEmpty()) return card
        // Long pages do not fit as a whole. Then each half of the work gets the part of the page that is about it.
        val whole = work.material.pages.withIndex().all { (index, it) -> it.page.text.length <= work.room.excerpts.getOrElse(index) { work.room.excerpts.last() } }
        val stages = work.material.procedure.stages
        val chunks = if (whole || isGeneral) listOf(stages) else stages.chunked((stages.size + 1) / 2)
        val said = mutableListOf<String>()
        val additions = List(stages.size) { mutableListOf<String>() }
        // In both languages, because an addition is in the owner's and the manual can be in any.
        val texts = stages.zip(wording.stages) { one, other -> if (one == other) one else "$other\n$one" }
        var place = 0
        fun withAdditions(): List<String> {
            val label = language.resources().getString(R.string.guide_on_this_car)
            return wording.stages.zip(additions) { stage, added -> if (added.isEmpty()) stage else "$stage $label ${added.joinToString(" ")}" }
        }
        // Sometimes the same part of the page is the best for both halves. Asking again would only take time.
        val questions = chunks.map { GuideText.adapt(task(work.material, work.room, it), work.language) }.distinct()
        work.onDraft(card, 0, questions.size)
        questions.forEachIndexed { index, question ->
            val answer = GuideText.readAdditions(work.ask(question, seen = index == 0))
            fun sure(text: String, general: List<String>) = if (isOnlyTheJob(text, name(work.material))) null else supported(text, work.pages, general, work.language)
                ?.takeUnless { ValueCheck.MARK in work.check.mark(it) || said.any { other -> isSame(it, other, 0.75) && isSame(other, it, 0.75) } }?.also { said += it }
            for (text in answer.steps) {
                val sure = sure(text, wording.stages) ?: continue
                // The general steps do not name this part, so the order of the manual decides.
                place = if (isGeneral) placeOf(sure, texts, place, (place..stages.lastIndex).toList()) ?: place else placeOf(sure, texts, place) ?: continue
                additions[place] += sure
            }
            card = card.copy(
                steps = withAdditions(),
                tools = card.tools + answer.tools.mapNotNull { sure(it, wording.tools) }.take(MAX_EXTRA),
                parts = card.parts + answer.parts.mapNotNull { sure(it, wording.parts) }.take(MAX_EXTRA),
            )
            work.onDraft(card, index + 1, questions.size)
        }
        // A torque of the manual that the model left out still goes to the step where the bolt is tightened.
        for (value in card.values) {
            if (value.source == null || value.source > work.material.pages.size || additions.any { all -> all.any { value.value.substringBefore(" / ") in it } }) continue
            if (NoteRow("", value.value).torque == null) continue
            val step = placeOf(value.name, texts, null, stages.indices.filter { "torque" in stages[it] }) ?: continue
            additions[step] += "${value.name}: ${value.value} [${value.source}]."
        }
        return card.copy(steps = withAdditions())
    }

    /** Waits again when the owner asked something in the meantime. */
    private suspend fun ask(instructions: String, question: String, pictures: List<ByteArray>, background: Boolean): String {
        val request = ChatRequest(instructions, emptyList(), question, pictures = pictures, limit = ADDITIONS, background = background)
        while (true) {
            try {
                var text = ""
                llm.reply(request).collect { text = it }
                return text
            } catch (_: InterruptedByOwner) {
                delay(1_000)
            }
        }
    }

    /** @param stages what this answer is about, to choose the right part of long pages */
    private suspend fun task(material: JobMaterial, room: Room, stages: List<String>): GuideText.Task = withContext(Dispatchers.Default) {
        val search = if (material.procedure.isGeneral) null else PageSearch.forQuestion("${material.job} ${stages.joinToString(" ")}")
        val excerpts = material.pages.mapIndexed { index, found ->
            val length = room.excerpts.getOrElse(index) { room.excerpts.last() }
            val text = if (search == null || found.page.text.length <= length) found.excerpt else search.excerpt(found.page.text, length)
            "[${index + 1}] ${found.document.title}, ${if (found.document.kind == DocumentKind.VIDEO) "video at ${VideoReader.clock(found.page.number)}" else "page ${found.page.number}"}\n$text"
        } + material.web?.pages.orEmpty().mapIndexed { index, page -> "[${material.pages.size + index + 1}] Web page, can be wrong: ${page.title}\n${page.excerpt}" }
        val values = values(material).filter { it.source != null }
        val job = listOf(material.job, material.procedure.name).filter { it.isNotEmpty() }.distinct().joinToString(" / ")
        GuideText.Task(job, material.question, car(material), excerpts.joinToString("\n\n"), values.joinToString("\n") { "- ${it.name}: ${it.value} [${it.source}]" })
    }

    private fun car(material: JobMaterial): String {
        val words = language.resources()
        val search = PageSearch.forQuestion(name(material))
        val specs = material.specs.filterNot { it.field.identifies }.map { words.getString(it.field.label) to it.value }
        // Details about this job first, because there is not room for all of them.
        val chosen = specs.sortedByDescending { search.matches(it.first) }.take(MAX_SPECS)
        return (listOf("" to material.car.identity, "Engine" to material.car.engine) + chosen).filter { it.second.isNotBlank() }
            .joinToString("\n") { (name, value) -> if (name.isEmpty()) "- $value" else "- $name: $value" }
    }

    /** The values for this job, exactly as printed: from the details of the car, its documents, and then web pages. */
    private fun values(material: JobMaterial): List<CardValue> {
        val words = language.resources()
        val search = PageSearch.forQuestion(name(material))
        val wide = PageSearch.forQuestion("${name(material)} ${material.procedure.settings}")
        val own = material.specs.filter { !it.field.identifies && it.value.isNotBlank() }.map { CardValue(words.getString(it.field.label), it.value, null) }
            .filter { search.matches(it.name) >= minOf(2, search.size) }.take(2)
        val printed = texts(material).withIndex()
            .flatMap { (index, text) -> ManualValues(listOf(text)).rows.map { CardValue(it.name, it.value, index + 1) } }
            .distinctBy { it.name.lowercase() to it.value.lowercase() }
            .map { it to wide.matches(it.name) }.filter { it.second >= minOf(2, wide.size) }
        // The best ones, in the order in which the pages print them.
        val best = printed.sortedByDescending { it.second }.take(MAX_VALUES).map { it.first }.toSet()
        return own + printed.map { it.first }.filter { it in best }
    }

    private fun texts(material: JobMaterial): List<String> = material.pages.map { it.page.text } + material.web?.pages.orEmpty().map { it.excerpt }

    private fun name(material: JobMaterial) = "${material.job} ${material.procedure.name}"

    private fun sources(material: JobMaterial): List<String> = material.pages.flatMap { listOf(it.page.text, it.excerpt) } + material.web?.pages.orEmpty().map { it.excerpt } +
        material.specs.map { it.value } + material.car.engine + material.car.description + material.question

    companion object {
        private const val TAG = "JobGuide"
        private const val ADDITIONS = 900

        /** Tools, parts and precautions that a card gets beside those of the library. */
        private const val MAX_EXTRA = 3
        private const val MAX_TITLE = 90

        /** What it counts for a stage that something is done there in the same way, such as filled in. */
        private const val SAME_ACTION = 1.5

        private val DIGITS = Regex("\\d+")

        /** Also "20W" and "EXAMPLE-123", because a part number is only right as a whole. */
        private val NUMBER = Regex("""\d+(?:[.,]\d+)?""")

        /** "(A)", a part in a drawing of the manual. */
        private val LETTER = Regex("""\((?:[A-Z]|\d{1,2})\)""")
        private const val MAX_SPECS = 8
        private const val MAX_VALUES = 9

        /** @param share how much of [one] has to be in [other] */
        private fun isSame(one: String, other: String, share: Double = 0.4): Boolean {
            val search = PageSearch.forQuestion(one)
            return search.size > 0 && search.matches(other) >= search.size * share
        }

        private const val INTERVAL = "every interval mile km month year"

        /** "Drain and refill the gearbox every 12,000 miles" from a service chart is the name of the job and no help with it. */
        fun isOnlyTheJob(addition: String, job: String): Boolean {
            val plain = NoteText.CITATION.replace(addition, "")
            if (LETTER.containsMatchIn(plain) || NoteText.MEASURE.findAll(plain).any { !DISTANCE.containsMatchIn(it.value) }) return false
            val said = PageSearch.forQuestion(plain.replace(Regex("""\d[\d.,]*"""), " "))
            return said.matches("$job $INTERVAL") == said.size
        }

        private val DISTANCE = Regex("""\d\s?(?:km|miles?)$""", RegexOption.IGNORE_CASE)

        /**
         * Whether a page is about other jobs than [job]. Its values are for those: the torque of the sump plug is wrong
         * for the plug of the radiator. A page that names no job, such as a list of torques, can be about any.
         */
        fun isAboutAnother(page: String, job: String): Boolean {
            val others = CarJob.entries.filter { it.isNamedIn(page) }
            if (others.isEmpty()) return false
            val own = CarJob.entries.filter { it.isNamedIn(job) }
            if (own.isNotEmpty()) return own.none { it in others }
            val search = PageSearch.forQuestion(job)
            return search.matches(page) < ceil(search.size * 0.6)
        }

        /** How many words of a sentence a page must share. Only words of the trade are known in several languages, so fewer agree with a page in another one. */
        private fun needed(said: PageSearch, language: AppLanguage) = if (language == AppLanguage.ENGLISH) (said.size + 1) / 2 else (said.size + 3) / 4

        /**
         * An addition with the page it comes from, or null when no page says it or the [general] texts already do.
         * A missing or wrong number is replaced by the page that agrees best.
         */
        fun supported(addition: String, pages: List<String>, general: List<String>, language: AppLanguage): String? {
            val cited = withoutRepeats(withoutWrong(addition, pages, language)).trim()
            val plain = NoteText.CITATION.replace(addition, "").trim()
            val said = PageSearch.forQuestion(plain)
            if (said.isEmpty) return null
            // Every number of it has to be on the page as well, or a page is named for a part number it does not have.
            val numbers = NUMBER.findAll(plain).map { it.value.replace(',', '.') }.toSet()
            fun hasNumbers(page: String) = numbers.isEmpty() || NUMBER.findAll(page).map { it.value.replace(',', '.') }.toSet().containsAll(numbers)
            if (plain.none(Char::isDigit) && !LETTER.containsMatchIn(plain) && general.any { said.matches(it) == said.size }) return null
            if (NoteText.CITATION.findAll(cited).toList().let { all -> all.isNotEmpty() && all.all { match -> DIGITS.findAll(match.value).any { hasNumbers(pages[it.value.toInt() - 1]) } } }) return cited
            val best = pages.indices.filter { hasNumbers(pages[it]) }.maxByOrNull { said.matches(pages[it]) } ?: return null
            return if (said.matches(pages[best]) >= maxOf(1, needed(said, language))) "${plain.trimEnd('.')} [${best + 1}]." else null
        }

        /**
         * The stage an addition is about, or null when that is not clear.
         *
         * @param stages with their English text, where a torque is called one
         * @param before the stage of the instruction before it, because manuals follow the order of the work
         * @param among the stages to choose from
         */
        fun placeOf(addition: String, stages: List<String>, before: Int?, among: List<Int> = stages.indices.toList()): Int? {
            val plain = NoteText.CITATION.replace(addition, "")
            val said = PageSearch.forQuestion(plain)
            val hits = stages.map(said::hits)
            // "Engine" is in nearly every stage and tells nothing, "leak" is only in one.
            val rarity = (0 until said.size).map { concept -> ln(1.0 + stages.size.toDouble() / hits.count { concept in it }.coerceAtLeast(1)) }
            val action = StepAction.of(plain)
            val tightens = NoteText.MEASURE.findAll(plain).any { NoteRow("", it.value).torque != null }
            fun isAlike(stage: String) = tightens && "torque" in stage || action != StepAction.OTHER && stage.lines().any { StepAction.of(it) == action }
            fun fit(index: Int): Double {
                val order = when {
                    before == null -> 0.0
                    index == before + 1 -> 0.4
                    index == before -> 0.3
                    index < before -> -0.6
                    else -> 0.0
                }
                return hits[index].sumOf { rarity[it] } + (if (isAlike(stages[index])) SAME_ACTION else 0.0) + order
            }
            return among.maxByOrNull(::fit)?.takeIf { hits[it].size >= 2 || hits[it].isNotEmpty() && isAlike(stages[it]) || before != null && isAlike(stages[it]) }
        }

        /**
         * Leaves out citations of pages that do not say anything like the sentence before them. Small models put a number
         * behind every sentence, also behind those of the usual procedure.
         */
        fun withoutWrong(text: String, pages: List<String>, language: AppLanguage): String {
            var from = 0
            return NoteText.CITATION.replace(withoutUnknown(text, pages.size)) { match ->
                val before = withoutUnknown(text, pages.size).substring(from, match.range.first)
                from = match.range.last + 1
                val said = PageSearch.forQuestion(before)
                val needed = needed(said, language)
                val right = Regex("\\d+").findAll(match.value).map { it.value.toInt() }.filter { said.matches(pages[it - 1]) >= needed }.toList()
                if (right.isEmpty()) "" else " [${right.joinToString(", ")}]"
            }
        }

        /** One citation of a page is enough for a step. */
        fun withoutRepeats(text: String): String {
            val seen = mutableSetOf<String>()
            return NoteText.CITATION.replace(text) { if (seen.add(it.value.trim())) it.value else "" }
        }

        /** Leaves out citations of excerpts that do not exist. */
        fun withoutUnknown(text: String, sources: Int): String = NoteText.CITATION.replace(text) { match ->
            val numbers = Regex("\\d+").findAll(match.value).map { it.value.toInt() }.filter { it in 1..sources }.distinct().toList()
            if (numbers.isEmpty()) "" else " [${numbers.joinToString(", ")}]"
        }
    }
}
