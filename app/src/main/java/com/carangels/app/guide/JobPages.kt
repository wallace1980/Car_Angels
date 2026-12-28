package com.carangels.app.guide

import com.carangels.app.data.DocumentPage
import com.carangels.app.data.PageSearch
import com.carangels.app.notes.ManualValues
import com.carangels.app.notes.StepAction
import com.carangels.app.service.ScheduleReader

/** Tells pages that explain how a job is done from pages that only name it. */
object JobPages {
    private val STEP = Regex("""^\s*(?:\(?\d{1,2}[.)]|\(?[a-h][.)]|step \d+|[•●▪-])\s*\p{L}""", RegexOption.IGNORE_CASE)

    /** "Brakes ........ 112", a line of a table of contents or an index. */
    private val CONTENTS = Regex("""\p{L}.*(?:\.{3,}|\s{2,}|,\s|\t)\s*\d{1,4}(?:[-–]\d{1,4})?\s*$""")

    /** How much more a page counts than its words alone say. */
    fun usefulness(page: DocumentPage): Double {
        val lines = page.text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0.0
        val steps = lines.count { STEP.containsMatchIn(it) }
        val actions = lines.count { StepAction.of(it) != StepAction.OTHER }
        val instructs = 1.0 + 0.06 * steps.coerceAtMost(8) + 0.04 * actions.coerceAtMost(12)
        val lists = when {
            lines.size >= 8 && lines.count { CONTENTS.containsMatchIn(it) } > lines.size / 2 -> 0.3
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
