package com.carangels.app.service

import com.carangels.app.AppLanguage
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.DocumentPage
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.PageLayout
import com.carangels.app.data.PageSearch
import com.carangels.app.data.ServiceItem
import com.carangels.app.web.WebResearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URI
import kotlin.math.roundToInt

/** What the search for services is doing now. */
sealed interface FindStep {
    /** Choosing pages among all documents. */
    data object Choosing : FindStep
    data class Reading(val source: String, val page: Int, val pages: Int) : FindStep

    /** Looking for one essential service that no chart gave. */
    data class Missing(val job: CarJob) : FindStep
    data object SearchingWeb : FindStep
    data object Translating : FindStep
}

/** @param webFailed the web could not be searched, so the result only comes from the documents */
class FoundServices(val services: List<FoundService>, val webFailed: Throwable? = null)

/**
 * Builds a service timetable from the car's documents, and fills it up from the web when the owner allows that.
 *
 * Every page is first read by [ScheduleReader], which copies charts and lists exactly. The model reads the pages that
 * are written as running text, and [ServiceText.parse] drops whatever it did not copy from the page. After that, each
 * essential service of [CarJob] that is still missing is looked for by its name. What nobody prints gets the usual
 * interval, marked as such, so that no timetable comes without an oil change.
 */
class ServiceFinder(
    private val garage: GarageRepository,
    private val web: WebResearch,
    private val llm: LlmEngine,
    private val language: LanguageSetting,
) {
    suspend fun find(car: Car, useWeb: Boolean, progress: (FindStep) -> Unit): FoundServices {
        progress(FindStep.Choosing)
        val found = inDocuments(car, progress).toMutableList()
        found += missingInDocuments(car, CarJob.entries - covered(found), progress)
        var failure: Throwable? = null
        if (useWeb) {
            try {
                found += onWeb(car, covered(found), progress)
            } catch (e: IOException) {
                failure = e
            }
        }
        // The documents of the owner count more than any website, so they come first.
        val all = withUsual(car, withoutRepeats(found.flatMap(::named)))
        progress(FindStep.Translating)
        val order = compareBy<FoundService>({ it.job?.ordinal ?: CarJob.entries.size }, { it.url != null }, { it.task.everyKm ?: Int.MAX_VALUE }, { it.task.everyMonths ?: Int.MAX_VALUE })
        return FoundServices(translated(all).sortedWith(order), failure)
    }

    private fun covered(found: List<FoundService>): Set<CarJob> =
        found.filter { it.task.kind != ServiceText.Kind.CHECK }.flatMap { CarJob.all(it.original ?: it.task.title) + listOfNotNull(it.job) }.toSet()

    private suspend fun inDocuments(car: Car, progress: (FindStep) -> Unit): List<FoundService> {
        val pages = withContext(Dispatchers.Default) {
            garage.pagesWith(car.id, WORDS, UNITS, limit = MOST_PAGES).map { it to ScheduleReader.score(it.text) }.filter { it.second >= MIN_SCORE }
                .sortedByDescending { it.second }.distinctBy { it.first.text }.take(MAX_PAGES).map { it.first }
        }
        return pages.flatMapIndexed { index, page ->
            val document = garage.document(page.documentId) ?: return@flatMapIndexed emptyList()
            progress(FindStep.Reading(document.title, index + 1, pages.size))
            read(page.text, mayAsk = index < MAX_ASKED).map { FoundService(it, document.title, documentId = document.id, page = page.number) }
        }
    }

    /** Looks for each of the [jobs] on every page that names it and prints an interval, whatever chapter it is in. */
    private suspend fun missingInDocuments(car: Car, jobs: List<CarJob>, progress: (FindStep) -> Unit): List<FoundService> {
        var asked = 0
        return jobs.mapNotNull { job ->
            progress(FindStep.Missing(job))
            val pages = withContext(Dispatchers.Default) {
                garage.pagesWith(car.id, job.pages, UNITS).filter { job.isNamedIn(it.text) }.sortedByDescending { ScheduleReader.score(it.text) }.distinctBy { it.text }
            }
            for (page in pages) {
                val interval = withContext(Dispatchers.Default) { ScheduleReader.intervalFor(job, page.text) } ?: continue
                return@mapNotNull found(job, interval.km, interval.months, page)
            }
            val page = pages.firstOrNull { ScheduleReader.score(it.text) >= MIN_SCORE } ?: return@mapNotNull null
            if (!job.isChange || asked >= MAX_ASKED_MISSING || llm.state.value !is EngineState.Ready) return@mapNotNull null
            asked++
            ask(job, page.text)?.let { found(job, it.everyKm, it.everyMonths, page) }
        }
    }

    private suspend fun found(job: CarJob, km: Int?, months: Int?, page: DocumentPage): FoundService? {
        val document = garage.document(page.documentId) ?: return null
        return FoundService(ServiceText.Task(name(job), km, months), document.title, documentId = document.id, page = page.number, job = job)
    }

    private suspend fun ask(job: CarJob, text: String): ServiceText.Task? {
        val part = PageSearch.forQuestion("${ENGLISH_NAMES[job] ?: name(job)} interval miles months").excerpt(text, ASKED_TEXT)
        val answer = llm.answer(ServiceText.INSTRUCTIONS, ServiceText.askFor(ENGLISH_NAMES[job] ?: name(job), part), limit = 80)
        // The model may answer with the interval of another job on the page, so the part has to name this one.
        return ServiceText.parse(answer, part).firstOrNull()?.takeIf { job.isNamedIn(part) }
    }

    private suspend fun onWeb(car: Car, covered: Set<CarJob>, progress: (FindStep) -> Unit): List<FoundService> {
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
        val open = (CarJob.entries - covered).toMutableSet()
        return pages.flatMapIndexed { index, page ->
            progress(FindStep.Reading(page.title, index + 1, pages.size))
            val text = page.excerpt.replace(Regex(" ?\\| ?"), PageLayout.CELL)
            val source = "${page.title} (${URI(page.url).host})"
            val services = read(text, mayAsk = true).map { FoundService(it, source, url = page.url) }
            open -= covered(services)
            services + open.toList().mapNotNull { job ->
                ScheduleReader.intervalFor(job, text)?.let { open -= job; FoundService(ServiceText.Task(name(job), it.km, it.months), source, url = page.url, job = job) }
            }
        }
    }

    private suspend fun read(text: String, mayAsk: Boolean): List<ServiceText.Task> {
        val exact = ScheduleReader.read(text)
        if (exact.size >= ENOUGH || !mayAsk || llm.state.value !is EngineState.Ready) return exact
        val part = PageSearch.forQuestion("service interval miles months").excerpt(text, ASKED_TEXT)
        return exact + ServiceText.parse(llm.answer(ServiceText.INSTRUCTIONS, ServiceText.question(part, language.current), limit = 700), part)
    }

    private fun name(job: CarJob): String = language.resources().getString(job.title)

    /**
     * Gives an essential service its own name, whatever the page calls it: "Fit new air cleaner element" is the air filter.
     * A row such as "Oil and filter" becomes one for each of the two. Rows that only name a part say what to do with it.
     */
    private fun named(service: FoundService): List<FoundService> {
        val printed = service.task.title
        val jobs = if (service.job != null) return listOf(service) else if (service.task.kind == ServiceText.Kind.CHECK) emptyList() else CarJob.all(printed).filter { it.isChange }
        if (jobs.isNotEmpty()) return jobs.map { service.copy(task = service.task.copy(title = name(it)), original = printed, job = it) }
        val part = CarJob.of(printed)?.takeIf { it.isOneJob && !it.isChange }
        if (part != null && service.task.kind != ServiceText.Kind.CHANGE && CarJob.saysNoAction(printed)) return listOf(service.copy(task = service.task.copy(title = name(part)), original = printed, job = part))
        if (service.task.kind == null || !CarJob.saysNoAction(printed)) return listOf(service.copy(job = CarJob.of(printed)))
        val text = if (service.task.kind == ServiceText.Kind.CHECK) R.string.service_check_part else R.string.service_change_part
        return listOf(service.copy(task = service.task.copy(title = language.resources().getString(text, printed)), original = printed, job = CarJob.of(printed)?.takeIf { !it.isChange }))
    }

    /** The first page that gives a job wins. "Change engine oil" and "Engine oil change" are the same job. */
    private fun withoutRepeats(found: List<FoundService>): List<FoundService> {
        val kept = linkedMapOf<Any, FoundService>()
        for (service in found) {
            val key = service.job?.takeIf { it.isOneJob } ?: ServiceText.key(service.task.title)
            val before = kept[key]
            kept[key] = when {
                before == null -> service
                // The oil change of a chart by distance and the one of a list by month belong together, from one source.
                before.source == service.source -> before.copy(task = before.task.copy(everyKm = before.task.everyKm ?: service.task.everyKm, everyMonths = before.task.everyMonths ?: service.task.everyMonths))
                else -> before
            }
        }
        // The name of the oil change includes the filter. It only gets a line of its own when it has another interval.
        val oil = kept[CarJob.ENGINE_OIL]?.task
        val filter = kept[CarJob.OIL_FILTER]?.task
        if (oil != null && filter != null && filter.everyKm == oil.everyKm && (filter.everyMonths == oil.everyMonths || filter.everyMonths == null)) kept -= CarJob.OIL_FILTER
        return kept.values.toList()
    }

    /** Adds the essential services nobody gave an interval for, with what a workshop does on a car of this age. */
    private fun withUsual(car: Car, found: List<FoundService>): List<FoundService> {
        val known = found.mapNotNull { it.job }.toSet() + found.filter { it.task.kind != ServiceText.Kind.CHECK }.flatMap { CarJob.all(it.original ?: it.task.title) }
        return found + (CarJob.entries - known).mapNotNull { job ->
            job.usualFor(car.year)?.let { FoundService(ServiceText.Task(name(job), it.km?.let { km -> round(km, car.unit) }, it.months), source = "", job = job, usual = true) }
        }
    }

    /** 15,000 km are 9,000 miles in a service book, not 9,321. */
    private fun round(km: Int, unit: DistanceUnit): Int = if (unit == DistanceUnit.KM) km else unit.toKm((unit.fromKm(km) / 1000f).roundToInt() * 1000)

    /** Job names in the owner's language. A name stays as printed when the model does not return one for each. */
    private suspend fun translated(found: List<FoundService>): List<FoundService> {
        // The app's own names are already in the right language.
        val foreign = found.filterNot { it.job?.isChange == true || it.usual || ServiceText.isIn(it.task.title, language.current) }
        if (foreign.isEmpty() || llm.state.value !is EngineState.Ready) return found
        val names = foreign.chunked(MAX_TRANSLATED).flatMap { part ->
            val answer = llm.answer(ServiceText.TRANSLATE, ServiceText.translate(part.map { it.task.title }, language.current), limit = 900)
            ServiceText.translations(answer, part.size) ?: part.map { it.task.title }
        }
        val byService = foreign.zip(names).toMap()
        return found.map { service -> byService[service]?.let { service.copy(task = service.task.copy(title = it), original = service.original ?: service.task.title) } ?: service }
    }

    private companion object {
        /** Full-text search for pages about regular services, in the five languages. */
        const val WORDS = "servic* OR maintenance OR lubricat* OR interval* OR every OR monthly OR schedule OR periodic* OR entretien OR vidange OR graissage OR revision OR " +
            "mantenimiento OR engrase OR cada OR manutenzione OR tagliando OR ogni OR wartung* OR schmier* OR inspektion* OR tous OR toutes OR alle OR each OR change* OR replace* OR renew*"

        /** A page without one of these cannot give an interval. */
        const val UNITS = "mile* OR mls OR km OR kms OR kilomet* OR chilomet* OR millas OR miglia OR meilen OR month* OR mois OR meses OR mesi OR mese OR monat* OR year* OR annual* OR ans OR anos OR anni OR jahr* OR jahrlich*"

        /** So the search also works in a small model's best language. */
        val ENGLISH_NAMES = mapOf(
            CarJob.ENGINE_OIL to "Change the engine oil", CarJob.OIL_FILTER to "Replace the oil filter", CarJob.AIR_FILTER to "Replace the air filter", CarJob.FUEL_FILTER to "Replace the fuel filter",
            CarJob.SPARK_PLUGS to "Replace the spark plugs", CarJob.COOLANT to "Change the coolant", CarJob.BRAKE_FLUID to "Change the brake fluid", CarJob.GEARBOX_OIL to "Change the gearbox oil",
            CarJob.AXLE_OIL to "Change the rear axle oil", CarJob.TIMING_BELT to "Replace the timing belt",
        )
        const val MIN_SCORE = 5
        const val MAX_PAGES = 14
        const val MOST_PAGES = 4_000
        const val MAX_ASKED = 5
        const val MAX_ASKED_MISSING = 5
        const val MAX_WEB = 6
        const val ENOUGH = 3
        const val ASKED_TEXT = 2600
        const val WEB_TEXT = 9000
        const val MAX_TRANSLATED = 20
    }
}

/**
 * A service the assistant found. The owner decides whether to keep it.
 *
 * @param original the name in the document, when the timetable uses another one
 * @param job the essential service it is, if any
 * @param usual no document or web page gave the interval
 */
data class FoundService(
    val task: ServiceText.Task,
    val source: String,
    val documentId: String? = null,
    val page: Int? = null,
    val url: String? = null,
    val original: String? = null,
    val job: CarJob? = null,
    val usual: Boolean = false,
) {
    /** @param before the service that this one completes, which keeps its history */
    fun toItem(carId: String, before: ServiceItem? = null) = (before ?: ServiceItem(carId = carId, title = "")).copy(
        title = task.title, everyKm = task.everyKm, everyMonths = task.everyMonths, documentId = documentId, page = page, url = url, usual = usual,
    )
}

/** What the model is asked, and how its answer is checked against the page. */
object ServiceText {
    /** What a chart asks for when its rows only name parts. */
    enum class Kind { CHANGE, CHECK }

    data class Task(val title: String, val everyKm: Int?, val everyMonths: Int?, val kind: Kind? = null)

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

    /** The same for two names of one job. Looking at a part and renewing it are two jobs. */
    fun key(title: String): Any {
        val job = CarJob.of(title)
        if (job?.isChange == true) return job
        return (PageSearch.forQuestion(title).key.takeIf { it.isNotEmpty() } ?: title.lowercase()) to CarJob.isOnlyCheck(title)
    }

    /** Asks for one job in a text that has its name and an interval, but no sentence the app understands by itself. */
    fun askFor(job: String, text: String): String = """
        |Text of a manual:
        |$text
        |
        |How often must this job be done: $job? Look only for the interval of exactly this job.
        |Write one line: $job | number | unit
        |The unit is one of these words: km, miles, months, years. Write NONE when the text does not give it.
    """.trimMargin()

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
            "${car.identity} air filter fuel filter spark plugs coolant change interval",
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
