package com.carangels.app.service

import com.carangels.app.AppLanguage
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.ServiceItem
import com.carangels.app.web.WebResearch
import java.net.URI

/** Lets the assistant look for regular services in the car's documents or on the web. */
class ServiceFinder(private val garage: GarageRepository, private val web: WebResearch, private val llm: LlmEngine, private val language: () -> AppLanguage) {
    /** @param progress called with the number of the page being read and how many there are */
    suspend fun inDocuments(car: Car, progress: (Int, Int) -> Unit): List<FoundService> {
        val pages = garage.findPages(car.id, "service interval miles", forText = 5, extraPictures = 0, excerpt = PAGE_TEXT)
        return pages.flatMapIndexed { index, found ->
            progress(index + 1, pages.size)
            read(found.excerpt).map {
                FoundService(it, found.document.title, documentId = found.document.id, page = found.page.number)
            }
        }.let(::withoutRepeats)
    }

    suspend fun onWeb(car: Car, progress: (Int, Int) -> Unit): List<FoundService> {
        val pages = web.read(
            query = "${car.identity} maintenance schedule service intervals",
            topic = "service interval miles",
            pages = 6, excerpt = PAGE_TEXT,
        ).filter { ServiceText.names(car.model, "${it.title} ${it.url} ${it.excerpt}") }
        return pages.flatMapIndexed { index, page ->
            progress(index + 1, pages.size)
            read(page.excerpt).map { FoundService(it, "${page.title} (${URI(page.url).host})", url = page.url) }
        }.let(::withoutRepeats)
    }

    private suspend fun read(text: String): List<ServiceText.Task> =
        ServiceText.parse(llm.answer(ServiceText.INSTRUCTIONS, ServiceText.question(text, language())), text)

    /** The first page that gives a job wins: pages are sorted by how well they match. */
    private fun withoutRepeats(found: List<FoundService>) = found.distinctBy { it.task.title.lowercase() }

    private companion object {
        const val PAGE_TEXT = 2600
    }
}

/** A service the assistant found. The owner decides whether to keep it. */
data class FoundService(
    val task: ServiceText.Task,
    val source: String,
    val documentId: String? = null,
    val page: Int? = null,
    val url: String? = null,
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
        return tasks.values.filter { (it.everyKm ?: MIN_KM) >= MIN_KM && (it.everyKm ?: 0) <= MAX_KM && (it.everyMonths ?: 0) <= MAX_MONTHS }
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

    private const val MIN_KM = 200
    private const val MAX_KM = 400_000
    private const val MAX_MONTHS = 240
}
