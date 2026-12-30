package com.carangels.app.guide

import android.content.res.Resources
import com.carangels.app.R
import com.carangels.app.notes.AnswerBlock
import com.carangels.app.notes.AnswerBlocks

/** @param source the number of the page it was copied from, or null for the details of the car */
data class CardValue(val name: String, val value: String, val source: Int?)

/** How to do one job on one car, as a garage would hand it to a mechanic. All texts are in the owner's language. */
data class JobCard(
    val title: String = "",
    val safety: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val parts: List<String> = emptyList(),
    val values: List<CardValue> = emptyList(),
    val steps: List<String> = emptyList(),
    val checks: List<String> = emptyList(),
    /** Its steps fit any part, because the library does not have this job. */
    val isGeneral: Boolean = false,
    /** What the owner has to know about this job on this car before the work begins: missing values, pages for other years, earlier work. */
    val notices: List<String> = emptyList(),
    /** The library does not have this job, and its steps are those of the manual in their order. */
    val isOfManual: Boolean = false,
) {
    /** The titles of the parts in one language. */
    data class Headings(
        val safety: String, val tools: String, val parts: String, val values: String, val steps: String, val checks: String,
        val part: String, val value: String, val source: String, val noValues: String, val origin: String, val general: String, val notices: String, val ofManual: String,
    ) {
        /** What to say before the steps, or null for a job of the library. */
        fun intro(card: JobCard): String? = if (card.isOfManual) ofManual else if (card.isGeneral) general else null

        companion object {
            fun of(words: Resources) = Headings(
                words.getString(R.string.guide_safety), words.getString(R.string.guide_tools), words.getString(R.string.guide_parts), words.getString(R.string.guide_values),
                words.getString(R.string.guide_steps), words.getString(R.string.guide_checks), words.getString(R.string.guide_part), words.getString(R.string.guide_value),
                words.getString(R.string.guide_source), words.getString(R.string.guide_no_values), words.getString(R.string.guide_origin),
                words.getString(R.string.guide_general), words.getString(R.string.guide_notices), words.getString(R.string.guide_of_manual),
            )
        }
    }

    /** @param finished false while it is being written, when a missing part can still come */
    fun markdown(words: Headings, finished: Boolean = true): String = buildString {
        fun list(title: String, lines: List<String>, mark: (Int) -> String = { "-" }) {
            if (lines.isEmpty()) return
            append("## $title\n")
            lines.forEachIndexed { index, line -> append("${mark(index)} $line\n") }
            append('\n')
        }
        if (title.isNotEmpty()) append("# $title\n\n")
        words.intro(this@JobCard)?.let { append("$it\n\n") }
        list(words.notices, notices)
        list(words.safety, safety)
        list(words.tools, tools)
        list(words.parts, parts)
        if (values.isNotEmpty()) {
            append("## ${words.values}\n| ${words.part} | ${words.value} | ${words.source} |\n|---|---|---|\n")
            values.forEach { append("| ${it.name.replace('|', '/')} | ${it.value} | ${it.source?.let { number -> "[$number]" } ?: "–"} |\n") }
            append('\n')
        } else if (finished) {
            append("## ${words.values}\n${words.noValues}\n\n")
        }
        list(words.steps, steps) { "${it + 1}." }
        list(words.checks, checks)
        if (finished) append(words.origin)
    }.trim()

    companion object {
        /** Reads a card back from an answer. Null when the answer is not one. */
        fun read(answer: String, words: Headings): JobCard? {
            var card = JobCard()
            var part = ""
            for (block in AnswerBlocks.of(answer)) when (block) {
                is AnswerBlock.Heading -> if (part.isEmpty() && card.title.isEmpty() && block.text !in words.all) card = card.copy(title = block.text) else part = block.text
                is AnswerBlock.Item -> card = when (part) {
                    words.notices -> card.copy(notices = card.notices + block.text)
                    words.safety -> card.copy(safety = card.safety + block.text)
                    words.tools -> card.copy(tools = card.tools + block.text)
                    words.parts -> card.copy(parts = card.parts + block.text)
                    words.steps -> card.copy(steps = card.steps + block.text)
                    words.checks -> card.copy(checks = card.checks + block.text)
                    else -> card
                }
                is AnswerBlock.Table -> if (part == words.values) {
                    card = card.copy(values = block.rows.map { CardValue(it[0], it.getOrElse(1) { "" }, it.getOrNull(2)?.filter(Char::isDigit)?.toIntOrNull()) })
                }
                is AnswerBlock.Text -> Unit
            }
            return card.copy(isGeneral = words.general in answer, isOfManual = words.ofManual in answer).takeIf { it.steps.size >= 3 && words.steps in answer && words.checks in answer }
        }

        private val Headings.all get() = setOf(notices, safety, tools, parts, values, steps, checks)
    }
}
