package com.carangels.app.service

import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.PageLayout

/**
 * Reads the service schedule of a manual without a model. Manuals print it in three ways, and all are understood:
 * a heading such as "Every 3,000 miles" with the jobs below it, a chart with a column for each distance, and single
 * sentences such as "Change the engine oil every 6 months".
 */
object ScheduleReader {
    /** One interval as printed. Either can be null, not both. */
    data class Interval(val km: Int?, val months: Int?)

    private const val NUMBER = """\d{1,3}(?:[ .,\u00a0\u202f]\d{3})+|\d+"""
    private const val KM = """km|kms|kilom[eè]t\p{L}*|chilometr\p{L}*"""
    private const val MILES = """miles?|mi\b|mls|millas|miglia|meilen"""
    private const val MONTHS = """months?|mois|meses|mesi|monate?n?"""
    private const val YEARS = """years?|yrs?|ans?|années?|años?|ann[io]|jahre?n?"""
    private const val WEEKS = """weeks?|semaines?|semanas?|settiman[ae]|wochen?"""
    /** "3,000 to 5,000 miles": the first number counts, to be safe. */
    private const val UNTIL = """\s*(?:-|–|—|to|or|à|a|bis)\s*"""
    private val DISTANCE = Regex("""(?<![\d.,])($NUMBER)(?:$UNTIL(?:$NUMBER))?\s*[- ]?(?:($KM)|($MILES))(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""(?<![\d.,])(\d{1,3})(?:$UNTIL\d{1,3})?\s*[- ]?(?:($MONTHS)|($YEARS)|($WEEKS))(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val WORDS = listOf(
        Regex("""\b(?:monthly|every month|once a month|mensuel\p{L}*|tous les mois|mensual\p{L}*|cada mes|mensil\p{L}*|ogni mese|monatlich)\b""", RegexOption.IGNORE_CASE) to 1,
        Regex("""\b(?:quarterly|trimestriel\p{L}*|trimestral\p{L}*|trimestral\p{L}*|vierteljährlich)\b""", RegexOption.IGNORE_CASE) to 3,
        Regex("""\b(?:twice a year|half.?yearly|semestriel\p{L}*|semestral\p{L}*|semestral\p{L}*|halbjährlich)\b""", RegexOption.IGNORE_CASE) to 6,
        Regex("""\b(?:yearly|annually|annual|every year|once a year|each year|annuel\p{L}*|tous les ans|chaque année|anual\p{L}*|cada año|annual\p{L}*|ogni anno|jährlich|jedes jahr)\b""", RegexOption.IGNORE_CASE) to 12,
    )
    private val EVERY = Regex("""\b(?:every|each|tous les|toutes les|chaque|cada|ogni|alle|jede[rsn]?|interval\p{L}*|intervall\p{L}*)\b""", RegexOption.IGNORE_CASE)
    private val SERVICE = Regex("""\b(?:service|maintenance|lubrication|inspection|entretien|révision|vidange|graissage|mantenimiento|revisión|engrase|manutenzione|tagliando|lubrificazione|wartung|schmierplan|inspektion)\b""", RegexOption.IGNORE_CASE)

    /** One time in the life of a new or rebuilt engine, not a regular service. */
    private val ONCE = Regex("""\b(?:first|initial|running.?in|run.?in|free service|premiers?|premières?|rodage|primer[oa]s?|rodaje|prim[oaie]|rodaggio|ersten?|einfahr\p{L}*)\b""", RegexOption.IGNORE_CASE)
    private val JOB = Regex(
        """\b(?:chang|replac|renew|check|inspect|adjust|clean|lubricat|grease|oil|drain|refill|fill|top|test|tighten|examin|rotat|set|flush|service|""" +
            """vidang|remplac|chang|contrôl|vérif|régl|nettoy|graiss|resserr|purg|""" +
            """cambi|sustitu|reempl|revis|comprob|ajust|limpi|engras|apret|purg|""" +
            """sostitu|controll|verific|regol|puli|ingrass|lubrific|serr|spurg|""" +
            """wechsel|ersetz|erneuer|prüf|kontroll|einstell|reinig|schmier|abschmier|nachzieh|entlüft)""",
        RegexOption.IGNORE_CASE,
    )
    private val TICK = Regex("""^(?:[xX×✓✔✗●•■▪*+oO0]|[A-Z]|[IRLACTG]{1,2}|\p{Lu}/\p{Lu})$""")
    private val MARK = Regex("""^\s*(?:[-*•·▪●–—]|\(?\d{1,2}[.)]|\(?[a-z][.)])\s*""")
    private const val MAX_TITLE = 80
    private const val MAX_JOBS_BELOW = 30

    /** How many sentences later "it" can still mean the part. */
    private const val FAR = 3

    /** How much a page looks like a service schedule. 0 when it says nothing about intervals. */
    fun score(text: String): Int {
        val lines = text.lines()
        val headings = lines.indices.map { chart(lines, it) != null }
        val intervals = lines.indices.count { intervalsIn(lines[it]).isNotEmpty() && (EVERY.containsMatchIn(lines[it]) || SERVICE.containsMatchIn(lines[it]) || headings[it]) }
        // A chart prints the distances without their unit beside them.
        val charts = headings.count { it }
        if (intervals + charts == 0) return 0
        return intervals * 3 + charts * 6 + lines.count { JOB.containsMatchIn(it) }.coerceAtMost(20) + if (SERVICE.containsMatchIn(text)) 4 else 0
    }

    /** Jobs in the language of the page. */
    fun read(text: String): List<ServiceText.Task> {
        val found = mutableListOf<ServiceText.Task>()
        val lines = joined(text.lines().map { it.trim() }.filter { it.isNotEmpty() })
        val letters = Letters.of(text)
        var columns: Chart? = null
        var months: List<Int>? = null
        var below: Interval? = null
        var count = 0
        for ((index, line) in lines.withIndex()) {
            val cells = line.split(PageLayout.CELL).map { it.trim() }
            monthsRow(cells)?.let { months = it }
            val chart = chart(lines, index)
            if (chart != null) {
                columns = chart
                below = null
                continue
            }
            if (columns != null && cells.size == columns.km.size + columns.lead) {
                val rows = fromChart(cells, columns, months?.takeIf { it.size == columns.km.size }, letters)
                if (rows.isNotEmpty()) {
                    found += rows
                    continue
                }
            }
            val intervals = intervalsIn(line)
            if (intervals.isNotEmpty()) {
                val interval = merge(intervals)
                val job = job(line)
                val opens = isHeading(line, job)
                below = if (opens && !ONCE.containsMatchIn(line)) interval else null
                count = 0
                if (!opens && job != null && EVERY_OR_ROW.any { it.containsMatchIn(line) } && !ONCE.containsMatchIn(line)) found += task(job, interval)
                continue
            }
            val heading = below ?: continue
            // The list ends with a line that is no job, such as the title of the next chapter.
            if (count++ >= MAX_JOBS_BELOW) below = null
            val title = clean(line.substringBefore(PageLayout.CELL))
            if (JOB.containsMatchIn(title) && title.length <= MAX_TITLE * 2) found += task(title, heading)
        }
        return join(found.filter { isJob(it.title) || CarJob.of(it.title) != null && !CHAT.containsMatchIn(it.title) })
    }

    /** Someone tells a story, as in forums. */
    private val CHAT = Regex("""\b(?:I|I['’]\p{L}+|my|me|we|our|us|he|she|they|would|think|say|guess|je|j['’]\p{L}+|mon|mes|nous|yo|nosotros|creo|io|mio|noi|ich|mein\p{L}*|wir|unser\p{L}*)\b""")
    private val INTERVAL_WORD = Regex("""\b(?:$MILES|km|kilom\p{L}+)\b""", RegexOption.IGNORE_CASE)
    private val NO_WORK = Regex("""specification|\bcosts?\b|\bprices?\b|[$€£]""", RegexOption.IGNORE_CASE)
    private val ANY_WORK = Regex("""(?:service|maintenance|inspection|schedule|entretien|révision|mantenimiento|revisión|manutenzione|tagliando|wartung|inspektion)""", RegexOption.IGNORE_CASE)
    private val NEW_SENTENCE = Regex("""\p{Ll}[.!?]\s+\p{Lu}""")
    private const val MAX_WORDS = 16
    private const val SHORT = 6

    /** Whether a text names something to do, such as "Change the engine oil" or "Front wheel bearings". */
    fun isJob(title: String): Boolean {
        val words = title.split(Regex("\\s+"))
        if (words.size > MAX_WORDS || '?' in title || CHAT.containsMatchIn(title) || NO_WORK.containsMatchIn(title) || ANY_WORK.matches(title.trim()) || INTERVAL_WORD.containsMatchIn(title) || NEW_SENTENCE.containsMatchIn(title)) return false
        return words.size <= SHORT || JOB.containsMatchIn(words.take(4).joinToString(" "))
    }

    /** "Every", or a table row that starts with the job. */
    private val EVERY_OR_ROW = listOf(EVERY, Regex(Regex.escape(PageLayout.CELL)), Regex(":"), WORDS[0].first, WORDS[1].first, WORDS[2].first, WORDS[3].first)

    /**
     * The columns of a chart.
     *
     * @param km the distance of each column
     * @param lead how many cells stand before the first distance: the job, and sometimes a page number or a part
     */
    private class Chart(val km: List<Int>, val lead: Int)

    /** A sentence that goes on in the next line, such as "Renew the fuel filter element / every 12,000 miles", is one line again. */
    private fun joined(lines: List<String>): List<String> {
        val result = mutableListOf<String>()
        for (line in lines) {
            val before = result.lastOrNull()
            val goesOn = before != null && line.first().isLowerCase() && before.last() !in ".:;" && PageLayout.CELL !in before && PageLayout.CELL !in line &&
                intervalsIn(before).isEmpty() && intervalsIn(line).isNotEmpty() && before.length + line.length < 220
            if (goesOn) result[result.lastIndex] = "$before $line" else result += line
        }
        return result
    }

    /** "Months | 6 | 12 | 18", the second heading of many charts. */
    private fun monthsRow(cells: List<String>): List<Int>? {
        if (cells.size < 4 || !Regex("(?<!\\p{L})(?:$MONTHS)(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(cells.first())) return null
        val numbers = cells.drop(1).map { it.toIntOrNull() ?: return null }
        return numbers.takeIf { it.zipWithNext().all { (a, b) -> b > a } && it.last() <= ServiceText.MAX_MONTHS }
    }

    /** The heading of a chart at line [index], or null. Its unit can also stand in a line close to it. */
    private fun chart(lines: List<String>, index: Int): Chart? {
        val line = lines[index]
        if (PageLayout.CELL !in line) return null
        val near = lines.subList((index - 3).coerceAtLeast(0), (index + 2).coerceAtMost(lines.size)).filter { it.length < 160 }.joinToString(" ")
        return headings(line, "") ?: headings(line, near)
    }

    /** @param near text around the line that may say which unit counts */
    private fun headings(line: String, near: String): Chart? {
        val cells = line.split(PageLayout.CELL).map { it.trim() }
        val numbers = cells.mapNotNull { cell -> Regex("""^(?:$NUMBER)(?=\s*(?:$KM|$MILES)?\.?$)""", RegexOption.IGNORE_CASE).find(cell)?.value?.filter(Char::isDigit)?.toIntOrNull() }
        val lead = cells.size - numbers.size
        if (numbers.size < 3 || lead > 2 || cells.take(lead).any { it.firstOrNull()?.isDigit() == true } || numbers.zipWithNext().any { (a, b) -> b <= a }) return null
        // Many charts count in thousands: "Miles x 1000 | 3 | 6 | 9 | 12".
        val thousands = Regex("""[x×]\s*1[ .,]?000|\bthousand|1[ .,]?000\s*(?:$KM|$MILES)""", RegexOption.IGNORE_CASE).containsMatchIn("$near $line")
        val scaled = if (thousands && numbers.last() <= 200) numbers.map { it * 1000 } else numbers
        if (scaled.first() < 500 || scaled.last() > 300_000) return null
        val miles = Regex("(?<!\\p{L})(?:$MILES)", RegexOption.IGNORE_CASE).containsMatchIn("$near $line")
        val km = Regex("(?<!\\p{L})(?:$KM)(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn("$near $line")
        if (!miles && !km) return null
        return Chart(if (miles && !km) scaled.map(DistanceUnit.MILES::toKm) else scaled, lead.coerceAtLeast(1)).takeIf { lead >= 1 }
    }

    /** What the letters in a chart stand for: "R = Replace, I = Inspect". */
    private class Letters(private val change: Set<String>, private val check: Set<String>) {
        fun kind(cell: String): ServiceText.Kind? {
            val parts = cell.uppercase().split('/', ' ')
            return if (parts.any { it in change }) ServiceText.Kind.CHANGE else if (parts.any { it in check }) ServiceText.Kind.CHECK else null
        }

        companion object {
            private val LEGEND = Regex("""(?<![\p{L}\d])(\p{Lu})\s*(?:[=:–-]|\|)\s*(\p{L}{4,}(?:\s\p{L}+)?)""")

            fun of(text: String): Letters {
                val legend = LEGEND.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
                val change = legend.filterValues { !CarJob.isOnlyCheck(it) && !CarJob.saysNoAction(it) && Regex("(?i)chang|repl|renew|rempl|vidang|cambi|sustit|reempl|sostit|wechs|ersetz|erneu").containsMatchIn(it) }.keys
                val check = legend.filterValues(CarJob::isOnlyCheck).keys
                // Nearly every English chart uses these, often with the explanation on another page.
                return if (change.isEmpty() && check.isEmpty()) Letters(setOf("R"), setOf("I")) else Letters(change, check)
            }
        }
    }

    /** One task, or two when a chart has a part looked at often and renewed now and then. */
    private fun fromChart(cells: List<String>, chart: Chart, months: List<Int>?, letters: Letters): List<ServiceText.Task> {
        val title = clean(cells.first())
        val marks = cells.drop(chart.lead)
        val ticked = marks.indices.filter { marks[it] != PageLayout.EMPTY && TICK.matches(marks[it]) }
        if (ticked.isEmpty() || title.count(Char::isLetter) < 4) return emptyList()
        // The distance between ticks is the interval. A single tick stands for its own distance.
        fun step(all: List<Int>, at: List<Int>): Int = (listOf(0) + at.map { all[it] }).zipWithNext { a, b -> b - a }.drop(if (at.size > 1) 1 else 0).min()
        fun task(at: List<Int>, kind: ServiceText.Kind?) = ServiceText.Task(short(title), step(chart.km, at), months?.let { step(it, at) }, kind)
        val changes = ticked.filter { letters.kind(marks[it]) == ServiceText.Kind.CHANGE }
        return when {
            changes.isEmpty() -> listOf(task(ticked, ServiceText.Kind.CHECK.takeIf { ticked.all { letters.kind(marks[it]) == ServiceText.Kind.CHECK } }))
            changes.size == ticked.size -> listOf(task(ticked, ServiceText.Kind.CHANGE.takeIf { CarJob.saysNoAction(title) }))
            else -> listOf(task(changes, ServiceText.Kind.CHANGE), task(ticked, ServiceText.Kind.CHECK))
        }
    }

    /**
     * The interval that a page prints for one job, also in the middle of a text: "The element should be renewed every
     * 12,000 miles". Null when no sentence gives both.
     */
    fun intervalFor(job: CarJob, text: String): Interval? {
        read(text).firstOrNull { task -> task.kind != ServiceText.Kind.CHECK && job in CarJob.all(task.title) }?.let { return Interval(it.everyKm, it.everyMonths) }
        if (!job.isNamedIn(text)) return null
        val sentences = text.replace(Regex("""\s*\n\s*"""), " ").split(Regex("""(?<=[.;!?])\s+(?=\p{Lu})"""))
        // "AIR CLEANER. The paper element cannot be washed. It must be renewed every 12,000 miles." names the part before.
        fun isAbout(index: Int): Boolean {
            if (job.isNamedIn(sentences[index])) return true
            if (CarJob.entries.any { it.isNamedIn(sentences[index]) } || job.isChange && !CarJob.asksForChange(sentences[index])) return false
            val named = (index - 1 downTo maxOf(0, index - FAR)).firstOrNull { before -> CarJob.entries.any { it.isNamedIn(sentences[before]) } } ?: return false
            return CarJob.entries.filter { it.isNamedIn(sentences[named]) } == listOf(job)
        }
        return sentences.filterIndexed { index, it -> it.length < 400 && !ONCE.containsMatchIn(it) && !CHAT.containsMatchIn(it) && intervalsIn(it).isNotEmpty() && isAbout(index) }.firstNotNullOfOrNull { sentence ->
            // "Clean it every 3,000 miles and renew it every 12,000 miles": the part with the right verb counts.
            val parts = sentence.split(Regex("""(?:,|;|\band\b|\bet\b|\by\b|\be\b|\bund\b)(?=[^\d]*\p{L}{3})""")).filter { intervalsIn(it).isNotEmpty() }
            val fitting = if (!job.isChange) parts else parts.filterNot(CarJob::isOnlyCheck)
            val chosen = fitting.firstOrNull { !job.isChange || !CarJob.saysNoAction(it) } ?: fitting.singleOrNull()
            chosen?.takeIf { EVERY.containsMatchIn(it) || WORDS.any { (word, _) -> word.containsMatchIn(it) } }?.let { merge(intervalsIn(it)) }
        }
    }

    private fun intervalsIn(line: String): List<Interval> {
        val distances = DISTANCE.findAll(line).mapNotNull { match ->
            val number = match.groupValues[1].filter(Char::isDigit).takeIf { it.length <= 6 }?.toInt() ?: return@mapNotNull null
            Interval(if (match.groupValues[2].isNotEmpty()) number else DistanceUnit.MILES.toKm(number), null).takeIf { checkNotNull(it.km) in ServiceText.MIN_KM..ServiceText.MAX_KM }
        }
        val times = TIME.findAll(line).mapNotNull { match ->
            val number = match.groupValues[1].toInt()
            val months = if (match.groupValues[2].isNotEmpty()) number else if (match.groupValues[3].isNotEmpty()) number * 12 else number / 4
            Interval(null, months).takeIf { months in 1..ServiceText.MAX_MONTHS }
        }
        val words = WORDS.mapNotNull { (pattern, months) -> Interval(null, months).takeIf { pattern.containsMatchIn(line) } }
        return (distances + times + words).toList()
    }

    /** "3,000 miles (5,000 km) or 3 months" is one interval. The first distance and the first time count. */
    private fun merge(intervals: List<Interval>) = Interval(intervals.firstNotNullOfOrNull { it.km }, intervals.firstNotNullOfOrNull { it.months })

    /** The words of a line without its intervals, or null when no job is left. */
    private fun job(line: String): String? {
        // In a table the first cell with words names the job. The others explain it.
        val cells = line.split(PageLayout.CELL)
        val named = if (cells.size < 3) null else cells.firstOrNull { cell -> intervalsIn(cell).isEmpty() && cell.count(Char::isLetter) >= 4 }
        var rest = (named ?: line).replace(PageLayout.CELL, " ").replace(DISTANCE, " ").replace(TIME, " ")
        for ((pattern, _) in WORDS) rest = rest.replace(pattern, " ")
        rest = clean(rest.replace(EVERY, " ").replace(Regex("""\(\s*(?:or|and|ou|et|o|y|e|oder|und|/)?\s*\)"""), " ")
            .replace(Regex("""(?i)\b(?:or|and|ou|et|oder|und|whichever|the sooner|at|after|à|nach|intervals?|of|about|approximately|approx)\b(?=\W*$)|^\W*(?:or|and|at|after|ou|oder)\b"""), " "))
        // "Oil changes: use a good oil" names the job first and explains it then.
        val name = rest.substringBefore(':')
        if (name.length < rest.length && JOB.containsMatchIn(name) && name.count(Char::isLetter) >= 5) rest = clean(name)
        return rest.takeIf { JOB.containsMatchIn(it) && it.count(Char::isLetter) >= 5 && it.length <= MAX_TITLE * 2 }
    }

    /** "Every 3,000 miles", "6,000 MILE SERVICE": an interval with nothing but the word service beside it. */
    private fun isHeading(line: String, job: String?): Boolean {
        val words = job?.replace(SERVICE, "")?.count(Char::isLetter) ?: return true
        return words < 5 || line.trimEnd().endsWith(':') && EVERY.find(line)?.range?.first?.let { it < 12 } == true
    }

    private fun clean(text: String): String = text.replace(MARK, "").replace(Regex("""\.{3,}.*$"""), "").replace(Regex("\\s+"), " ")
        .trim(' ', ',', ';', ':', '.', '-', '–', '|', '(', '/').replace(Regex("""\s+([,.;)])"""), "$1").replaceFirstChar(Char::uppercase)

    /** A long name ends at a comma or a bracket, not in the middle of a word. */
    private fun short(title: String): String {
        if (title.length <= MAX_TITLE) return title
        val cut = title.take(MAX_TITLE)
        val end = cut.lastIndexOfAny(charArrayOf(',', ';', '(', '.')).takeIf { it >= 12 } ?: cut.lastIndexOf(' ')
        return clean(cut.take(end))
    }

    private fun task(title: String, interval: Interval) = ServiceText.Task(short(title), interval.km, interval.months)

    /** The same job can have its distance and its time in two places. */
    private fun join(tasks: List<ServiceText.Task>): List<ServiceText.Task> =
        tasks.groupBy { it.title.lowercase() to it.kind }.values.map { same ->
            ServiceText.Task(same.first().title, same.firstNotNullOfOrNull { it.everyKm }, same.firstNotNullOfOrNull { it.everyMonths }, same.first().kind)
        }
}
