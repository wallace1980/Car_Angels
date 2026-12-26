package com.carangels.app.notes

import java.util.Locale

/**
 * The torques, clearances and quantities printed on pages of the manual, in the manual's own words. They go into a note
 * without passing through the model, which can leave out a value or give a torque to the wrong bolt.
 */
class ManualValues(pages: List<String>) {
    /** In the order of the pages. */
    val rows: List<NoteRow> = pages.flatMap { it.lines() }.flatMap(::read).distinctBy { it.name.lowercase() to key(it.value) }

    private val names = rows.groupBy({ key(it.value) }, { it.name })

    /** What the manual calls [value], or null when the pages do not contain it. */
    fun nameOf(value: String): String? = names[key(value)]?.take(MAX_NAMES)?.joinToString(" / ")

    /** The rows to print. When there are more than [limit], those that share the most with the job, by [relevance]. */
    fun rows(limit: Int, relevance: (String) -> Int): List<NoteRow> {
        val chosen = if (rows.size <= limit) rows else rows.sortedByDescending { relevance(it.name) }.take(limit)
        return rows.filter { it in chosen }
    }

    private fun read(line: String): List<NoteRow> {
        val found = mutableListOf<NoteRow>()
        var from = 0
        for (match in NoteText.MEASURE.findAll(line)) {
            val before = line.substring(from, match.range.first)
            from = match.range.last + 1
            if (found.isNotEmpty() && before.none(Char::isLetterOrDigit)) {
                // The same value in another unit: "70 Nm (52 lb ft)".
                found += found.removeAt(found.lastIndex).let { it.copy(value = "${it.value} / ${match.value.trim()}") }
                continue
            }
            val name = NoteText.sentences(before).last().trim(::isEdge).replace(LAST_WORD, "").trim(::isEdge)
            // Text that starts in the middle of a sentence does not say what the value is for.
            if (name.length in 3..MAX_NAME && name.first().let { it.isUpperCase() || it.isDigit() }) found += NoteRow(name, match.value.trim())
        }
        return found
    }

    private fun isEdge(char: Char) = char.isWhitespace() || char in ".,;:=|-–—(•*"

    /** The same text for "70 Nm" and "70.0 N·m", and for "2,5 mm" and "2.5mm". */
    private fun key(value: String): String {
        val first = NoteText.MEASURE.find(value)?.value ?: value
        return NoteRow("", first).torque?.let { "%.1f Nm".format(Locale.ROOT, it) } ?: first.lowercase().replace(',', '.').filterNot(Char::isWhitespace)
    }

    private companion object {
        const val MAX_NAME = 70
        const val MAX_NAMES = 3

        /** "Minimum disc thickness is", "Tighten the plug to". */
        val LAST_WORD = Regex("""\s(?:is|to|at|of|for|with|about|est de|est|à|a|de|pour|es de|es|para|è di|è|di|per|beträgt|ist|mit|auf|von|für)$""", RegexOption.IGNORE_CASE)
    }
}
