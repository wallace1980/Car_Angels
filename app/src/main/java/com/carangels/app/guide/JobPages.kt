package com.carangels.app.guide

import com.carangels.app.data.DocumentPage
import com.carangels.app.data.PageLayout
import com.carangels.app.data.PageSearch
import com.carangels.app.notes.ManualValues
import com.carangels.app.notes.NoteText
import com.carangels.app.notes.StepAction
import com.carangels.app.service.CarJob
import com.carangels.app.service.ScheduleReader
import com.carangels.app.state.CarAreas

/** Tells pages that explain how a job is done from pages that only name it. */
object JobPages {
    private val STEP = Regex("""^\s*(?:\(?\d{1,2}[.)]|\(?[a-h][.)]|step \d+|[•●▪-])\s*\p{L}""", RegexOption.IGNORE_CASE)

    /** "Brakes ........ 112", a line of a table of contents or an index. */
    private val CONTENTS = Regex("""\p{L}.*(?:\.{3,}|\s{2,}|,\s|\t)\s*\d{1,4}(?:[-–]\d{1,4})?\s*$""")

    private val CONTENTS_TITLE = Regex("""^\W*(?:table of )?(?:contents|index|sommaire|table des matières|índice|indice|inhalt(?:sverzeichnis)?)\W*$""", RegexOption.IGNORE_CASE)

    /** A list of chapters. It names every job and explains none. */
    fun isContents(text: String): Boolean {
        val lines = text.lines().filter { it.isNotBlank() }
        return lines.take(4).any(CONTENTS_TITLE::matches) || lines.size >= 8 && lines.count { CONTENTS.containsMatchIn(it) } > lines.size / 2
    }

    /** "COOLING SYSTEM", "3.2 Front brakes" */
    private val HEADING = Regex("""^(?:\d{1,2}(?:\.\d{1,2})+\.?\s+)?\p{Lu}[^.;:!?]{2,58}$""")

    private fun isHeading(line: String): Boolean {
        val text = line.trim()
        if (!HEADING.matches(text) || PageLayout.CELL in text || NoteText.MEASURE.containsMatchIn(text) || text.split(' ').size > 8) return false
        return text.first().isDigit() || text.none(Char::isLowerCase)
    }

    private fun isAnotherSection(heading: String, job: String): Boolean {
        val section = CarAreas.all(heading)
        val own = CarAreas.all(job)
        if (section.isEmpty() || own.isEmpty()) return false
        if (section.none { it in own }) return true
        // Oil and coolant are both about the engine, but they are two jobs.
        val named = CarJob.entries.filter { it.isNamedIn(heading) }
        val wanted = CarJob.entries.filter { it.isNamedIn(job) }
        return named.isNotEmpty() && wanted.isNotEmpty() && named.all { it.isChange && it !in wanted }
    }

    /**
     * A page without the parts that are about other jobs than [job]. Manuals often have the oil change and the brakes on
     * one page, and a small model takes a step from the wrong one.
     */
    fun about(text: String, job: String): String {
        var other = false
        val kept = text.lines().filter { line ->
            if (isHeading(line)) other = isAnotherSection(line, job)
            !other
        }
        // A heading of a page that is all about something else is no reason to show nothing.
        return if (kept.count { it.isNotBlank() } < 2) text else kept.joinToString("\n")
    }

    /** How much more a page counts than its words alone say. */
    fun usefulness(page: DocumentPage): Double {
        val lines = page.text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0.0
        val steps = lines.count { STEP.containsMatchIn(it) }
        val actions = lines.count { StepAction.of(it) != StepAction.OTHER }
        val instructs = 1.0 + 0.06 * steps.coerceAtMost(8) + 0.04 * actions.coerceAtMost(12)
        val lists = when {
            isContents(page.text) -> 0.3
            // A service chart names every job and explains none.
            steps < 4 && ScheduleReader.score(page.text) >= CHART -> 0.5
            else -> 1.0
        }
        return instructs * lists
    }

    /** How many values on a page belong to what [search] looks for. */
    fun values(text: String, search: PageSearch): Int = ManualValues(listOf(text)).rows.count { search.matches(it.name) >= minOf(2, search.size) }

    private const val CHART = 14
}
