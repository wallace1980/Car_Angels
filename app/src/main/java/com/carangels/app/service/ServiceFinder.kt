package com.carangels.app.service

import com.carangels.app.AppLanguage
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.PageLayout
import com.carangels.app.data.PageSearch
import com.carangels.app.data.ServiceItem
import com.carangels.app.web.WebResearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI

/** What the search for services is doing now. */
sealed interface FindStep {
    /** Choosing pages among all documents. */
    data object Choosing : FindStep
    data class Reading(val source: String, val page: Int, val pages: Int) : FindStep
    data object SearchingWeb : FindStep
    data object Translating : FindStep
}

/** @param webFailed the web could not be searched, so the result only comes from the documents */
class FoundServices(val services: List<FoundService>, val webFailed: Throwable? = null)

/**
 * Builds a service timetable from the car's documents, and fills it up from the web when the owner allows that.
 *
 * Every page is first read by [ScheduleReader], which copies charts and lists exactly. The model reads the pages that
 * are written as running text, and [ServiceText.parse] drops whatever it did not copy from the page.
 */
class ServiceFinder(private val garage: GarageRepository, private val web: WebResearch, private val llm: LlmEngine, private val language: () -> AppLanguage) {
    suspend fun find(car: Car, useWeb: Boolean, progress: (FindStep) -> Unit): FoundServices {
        progress(FindStep.Choosing)
        val documents = inDocuments(car, progress)
        var failure: Throwable? = null
        val online = if (!useWeb) emptyList() else try {
            onWeb(car, progress)
        } catch (e: IOException) {
            failure = e
            emptyList()
        }
        // The documents of the owner count more than any website, so they come first.
        val all = withoutRepeats(documents + online)
        progress(FindStep.Translating)
        return FoundServices(translated(all).sortedWith(compareBy({ it.url != null }, { it.task.everyKm ?: Int.MAX_VALUE }, { it.task.everyMonths ?: Int.MAX_VALUE })), failure)
    }

    private suspend fun inDocuments(car: Car, progress: (FindStep) -> Unit): List<FoundService> {
        val pages = withContext(Dispatchers.Default) {
            garage.pagesWith(car.id, WORDS).map { it to ScheduleReader.score(it.text) }.filter { it.second >= MIN_SCORE }
                .sortedByDescending { it.second }.distinctBy { it.first.text }.take(MAX_PAGES).map { it.first }
        }
        return pages.flatMapIndexed { index, page ->
            val document = garage.document(page.documentId) ?: return@flatMapIndexed emptyList()
            progress(FindStep.Reading(document.title, index + 1, pages.size))
            read(page.text, mayAsk = index < MAX_ASKED).map { FoundService(it, document.title, documentId = document.id, page = page.number) }
        }
    }

    private suspend fun onWeb(car: Car, progress: (FindStep) -> Unit): List<FoundService> {
        progress(FindStep.SearchingWeb)
        val pages = ServiceText.searches(car).flatMapIndexed { index, words ->
            try {
                web.read(words, topic = "service interval miles months", pages = 5, excerpt = WEB_TEXT)
            } catch (e: IOException) {
                // The first search decides whether there is a connection. The others are extra.
                if (index == 0) throw e else emptyList()
            }
        }.distinctBy { it.url }.filter { ServiceText.names(car.model, "${it.title} ${it.url} ${it.excerpt}") && ScheduleReader.score(it.excerpt) >= MIN_SCORE }
            .sortedByDescending { ScheduleReader.score(it.excerpt) }
            // A page about the modern car with the same name gives wrong intervals.
            .let { all -> all.filter { ServiceText.isOfTime(car.year, "${it.title} ${it.url} ${it.excerpt}") }.ifEmpty { all } }.take(MAX_WEB)
        return pages.flatMapIndexed { index, page ->
            progress(FindStep.Reading(page.title, index + 1, pages.size))
            read(page.excerpt.replace(Regex(" ?\\| ?"), PageLayout.CELL), mayAsk = true).map { FoundService(it, "${page.title} (${URI(page.url).host})", url = page.url) }
        }
    }

    private suspend fun read(text: String, mayAsk: Boolean): List<ServiceText.Task> {
        val exact = ScheduleReader.read(text)
        if (exact.size >= ENOUGH || !mayAsk || llm.state.value !is EngineState.Ready) return exact
        val part = PageSearch.forQuestion("service interval miles months").excerpt(text, ASKED_TEXT)
        return exact + ServiceText.parse(llm.answer(ServiceText.INSTRUCTIONS, ServiceText.question(part, language()), limit = 700), part)
    }

    /** The first page that gives a job wins. "Change engine oil" and "Engine oil change" are the same job. */
    private fun withoutRepeats(found: List<FoundService>): List<FoundService> {
        val kept = linkedMapOf<Any, FoundService>()
        for (service in found) {
            val key = ServiceText.key(service.task.title)
            val before = kept[key]
            kept[key] = when {
                before == null -> service
                // The oil change of a chart by distance and the one of a list by month belong together, from one source.
                before.source == service.source -> before.copy(task = before.task.copy(everyKm = before.task.everyKm ?: service.task.everyKm, everyMonths = before.task.everyMonths ?: service.task.everyMonths))
                else -> before
            }
        }
        return kept.values.toList()
    }

    /** Job names in the owner's language. A name stays as printed when the model does not return one for each. */
    private suspend fun translated(found: List<FoundService>): List<FoundService> {
        val foreign = found.filterNot { ServiceText.isIn(it.task.title, language()) }
        if (foreign.isEmpty() || llm.state.value !is EngineState.Ready) return found
        val names = foreign.chunked(MAX_TRANSLATED).flatMap { part ->
            val answer = llm.answer(ServiceText.TRANSLATE, ServiceText.translate(part.map { it.task.title }, language()), limit = 900)
            ServiceText.translations(answer, part.size) ?: part.map { it.task.title }
        }
        val byService = foreign.zip(names).toMap()
        return found.map { service -> byService[service]?.let { service.copy(task = service.task.copy(title = it), original = service.task.title) } ?: service }
    }

    private companion object {
        /** Full-text search for pages about regular services, in the five languages. */
        const val WORDS = "servic* OR maintenance OR lubricat* OR interval* OR every OR monthly OR schedule OR periodic* OR entretien OR vidange OR graissage OR revision OR " +
            "mantenimiento OR engrase OR cada OR manutenzione OR tagliando OR ogni OR wartung* OR schmier* OR inspektion*"
        const val MIN_SCORE = 5
        const val MAX_PAGES = 14
        const val MAX_ASKED = 5
        const val MAX_WEB = 6
        const val ENOUGH = 3
        const val ASKED_TEXT = 2600
        const val WEB_TEXT = 9000
        const val MAX_TRANSLATED = 20
    }
}

/** A service the assistant found. The owner decides whether to keep it. */
data class FoundService(
    val task: ServiceText.Task,
    val source: String,
    val documentId: String? = null,
    val page: Int? = null,
    val url: String? = null,
    /** The name in the document, when it was translated. */
    val original: String? = null,
) {
    fun toItem(carId: String) = ServiceItem(
        carId = carId, title = task.title, everyKm = task.everyKm, everyMonths = task.everyMonths,
        documentId = documentId, page = page, url = url,
    )
}

/** What the model is asked, and how its answer is checked against the page. */
object ServiceText {
    data class Task(val title: String, val everyKm: Int?, val everyMonths: Int?)

    const val INSTRUCTIONS =
        "You copy maintenance intervals out of car manuals. You never add an interval that is not in the text."

    /** @param language in which the names of the jobs are written */
    fun question(text: String, language: AppLanguage): String = """
        |Text of one page:
        |$text
        |
        |List the regular maintenance jobs on this page that have an interval. Write one line for each job, like this:
        |job | number | unit
        |Write each job in ${language.englishName}.
        |The unit is always one of these words: km, miles, months, years.
        |If a job has both a distance and a time, write two lines for it. For example, "every 5,000 miles or 4 months, change the oil" becomes:
        |Change the oil | 5000 | miles
        |Change the oil | 4 | months
        |If there are no intervals, write NONE.
    """.trimMargin()

    const val TRANSLATE = "You translate the names of car maintenance jobs. You keep the order and leave nothing out."

    fun translate(names: List<String>, language: AppLanguage): String =
        "Translate these jobs to ${language.englishName}, in short words a mechanic uses. Write one line for each, with the same number:\n" +
            names.mapIndexed { index, name -> "${index + 1}. $name" }.joinToString("\n")

    /** The translated names, or null when the answer does not have exactly one for each. */
    fun translations(answer: String, count: Int): List<String>? {
        val lines = answer.lines().mapNotNull { Regex("""^\W*(\d{1,2})[.)]\W*\s*(\S.*)$""").find(it) }.associate { it.groupValues[1].toInt() to it.groupValues[2].replace("**", "").trim().trimEnd('.') }
        return (1..count).map { lines[it]?.take(80)?.replaceFirstChar(Char::uppercase) ?: return null }
    }

    /** Whether a name is already in the owner's language, by its small words and the verbs of the trade. */
    fun isIn(name: String, language: AppLanguage): Boolean {
        val words = name.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        val hits = AppLanguage.entries.associateWith { words.count { word -> KNOWN.getValue(it).any { start -> if (start.endsWith('.')) word == start.dropLast(1) else word.startsWith(start) } } }
        val most = hits.values.max()
        // Most names without any known word are English, such as "Minor service".
        return if (most == 0) language == AppLanguage.ENGLISH else hits.getValue(language) == most
    }

    private val KNOWN = mapOf(
        AppLanguage.ENGLISH to "chang check replac clean adjust grease lubricat inspect oil. and. the. of. filter. renew top. brake. wheel fluid engine. level. drain refill tighten",
        AppLanguage.FRENCH to "vidang contrôl remplac nettoy régl graiss vérif huile de. du. des. la. le. les. et. filtre frein moteur niveau bougie",
        AppLanguage.SPANISH to "cambi comprob sustitu limpi ajust engras revis aceite de. del. la. el. los. las. y. filtro freno motor. nivel bujía",
        AppLanguage.ITALIAN to "cambi. cambio sostitu controll puli regol ingrass verific olio di. del. della. dei. e. il. la. filtro fren motore livello candel",
        AppLanguage.GERMAN to "wechsel ersetz prüf kontroll reinig einstell schmier öl motoröl und. der. die. das. den. filter. bremse motor. stand. zündkerz",
    ).mapValues { it.value.split(' ') }

    /** The same for two names of one job. */
    fun key(title: String): Any = PageSearch.forQuestion(title).key.takeIf { it.isNotEmpty() } ?: title.lowercase()

    /**
     * Whether a web page names the model. General pages of a make mostly give intervals for its modern cars, and small
     * models do not notice. The first word is enough when it is long: "911" for a 911 T, but "XK 120" in full.
     */
    fun names(model: String, page: String): Boolean {
        val words = model.trim().split(Regex("\\s+"))
        val name = if (words.first().length >= 3) words.first() else words.joinToString(" ")
        val pattern = name.split(Regex("[\\s-]+")).joinToString("[\\s_-]*") { Regex.escape(it) }
        return Regex("(?<![\\p{L}\\p{N}])$pattern(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).containsMatchIn(page)
    }

    /** Whether a text names a year close to the car's own. */
    fun isOfTime(year: Int?, text: String): Boolean {
        if (year == null) return false
        // "1965-89" and "1965 to 1989" name all the years between them.
        val ranges = Regex("""(?<!\d)((?:19|20)\d\d)\s?(?:-|–|—|to|bis|à)\s?((?:19|20)?\d\d)(?!\d)""").findAll(text).any { match ->
            val from = match.groupValues[1].toInt()
            val to = match.groupValues[2].let { if (it.length == 2) from / 100 * 100 + it.toInt() else it.toInt() }
            to - from in 1..MAX_YEARS && year in from..to
        }
        return ranges || Regex("""(?<!\d)(?:19|20)\d\d(?!\d)""").findAll(text).any { kotlin.math.abs(it.value.toInt() - year) <= 3 } ||
            year < CLASSIC && Regex("""\b(?:classic|vintage|air.?cooled|collector|oldtimer)\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    /** What the search engine receives. A modern car with the same name would otherwise fill the results. */
    fun searches(car: Car): List<String> {
        val name = "${car.make} ${car.model}".trim()
        return listOfNotNull(
            "${car.identity} maintenance schedule service intervals",
            "${car.identity} owners manual maintenance every miles",
            "classic $name service intervals oil change valve adjustment every miles".takeIf { car.year != null && car.year < CLASSIC },
        )
    }

    private const val CLASSIC = 1995
    private const val MAX_YEARS = 40

    /** Keeps only lines whose number and unit are really printed in [source]. Small models sometimes invent them. */
    fun parse(answer: String, source: String): List<Task> {
        val printed = numbersIn(source)
        val lower = source.lowercase()
        val tasks = linkedMapOf<String, Task>()
        for (line in answer.lines()) {
            val cells = line.trim().trim('|').split('|').map { it.trim().trim('*', '-', '•').trim() }
            if (cells.size < 3) continue
            val title = cells[0].replace(Regex("^\\d+[.)]\\s*"), "").replaceFirstChar(Char::uppercase).take(80)
            val number = digits(cells[1])?.takeIf { it > 0 } ?: continue
            if (title.length < 3 || number !in printed) continue
            val unit = Unit.entries.find { it.names.containsMatchIn(cells[2].lowercase()) } ?: continue
            if (!unit.names.containsMatchIn(lower)) continue
            val before = tasks[title.lowercase()] ?: Task(title, null, null)
            tasks[title.lowercase()] = when (unit) {
                Unit.KM -> before.copy(everyKm = before.everyKm ?: number)
                Unit.MILES -> before.copy(everyKm = before.everyKm ?: DistanceUnit.MILES.toKm(number))
                Unit.MONTHS -> before.copy(everyMonths = before.everyMonths ?: number)
                Unit.YEARS -> before.copy(everyMonths = before.everyMonths ?: (number * 12))
            }
        }
        return tasks.values.filter { ScheduleReader.isJob(it.title) && (it.everyKm ?: MIN_KM) >= MIN_KM && (it.everyKm ?: 0) <= MAX_KM && (it.everyMonths ?: 0) <= MAX_MONTHS }
    }

    private enum class Unit(val names: Regex) {
        KM(Regex("""\bkm|kilom""")),
        MILES(Regex("""\bmiles?\b|\bmi\b""")),
        MONTHS(Regex("""\bmonth|\bmois\b|\bmonat|\bmesi\b|\bmeses\b""")),
        YEARS(Regex("""\byear|\bans?\b|\bannées?\b|\bjahr|\bann[io]\b|\baños?\b""")),
    }

    /** "3,000", "3.000" and "3 000" are all 3000. */
    private val NUMBER = Regex("""\d{1,3}(?:[,.\u00a0\u202f ]\d{3})+(?!\d)|\d+""")

    private fun digits(text: String): Int? =
        NUMBER.find(text)?.value?.filter(Char::isDigit)?.takeIf { it.length <= 7 }?.toInt()

    private fun numbersIn(text: String): Set<Int> =
        NUMBER.findAll(text).mapNotNull { it.value.filter(Char::isDigit).takeIf { digits -> digits.length <= 7 }?.toInt() }.toSet() +
            // "Every year" and "yearly" print no number.
            (if (Regex("""yearly|annual|every year|once a year|every month|tous les ans|chaque année|jährlich|jedes jahr|alle jahre|cada año|anual|ogni anno|annuale""", RegexOption.IGNORE_CASE).containsMatchIn(text)) setOf(1) else emptySet())

    const val MIN_KM = 200
    const val MAX_KM = 400_000
    const val MAX_MONTHS = 240
}
