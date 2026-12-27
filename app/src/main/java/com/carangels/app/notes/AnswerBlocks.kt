package com.carangels.app.notes

/** A part of an answer, so tables and steps can be shown as such instead of as marks in a text. */
sealed interface AnswerBlock {
    data class Heading(val text: String) : AnswerBlock
    data class Text(val text: String) : AnswerBlock

    /** @param number of the step, or null in a list with bullets */
    data class Item(val number: Int?, val text: String, val level: Int) : AnswerBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : AnswerBlock
}

/** Reads the marks that models write: headings, lists and tables. */
object AnswerBlocks {
    private val HEADING = Regex("""^\s*#{1,6}\s+(.+?)\s*#*$""")
    private val BOLD_LINE = Regex("""^\s*\*\*([^*]{2,60}?):?\*\*:?\s*$""")
    private val STEP = Regex("""^(\s*)(?:\*\*)?(\d{1,2})[.)](?:\*\*)?\s+(.+)$""")
    private val BULLET = Regex("""^(\s*)[*•–-]\s+(.+)$""")
    private val RULE = Regex("""^\s*\|?[\s:|-]*-{2,}[\s:|-]*\|?\s*$""")
    private val EMPTY_SOURCE = Regex("""\s?\[N/?A]""", RegexOption.IGNORE_CASE)

    private const val LONG_TITLE = 40

    fun of(answer: String): List<AnswerBlock> {
        val blocks = mutableListOf<AnswerBlock>()
        val lines = answer.replace(EMPTY_SOURCE, "").lines()
        var at = 0
        while (at < lines.size) {
            val line = lines[at]
            if (isRow(line)) {
                val end = (at until lines.size).firstOrNull { !isRow(lines[it]) && !RULE.matches(lines[it]) } ?: lines.size
                table(lines.subList(at, end))?.let { blocks += it } ?: lines.subList(at, end).forEach { addText(blocks, it) }
                at = end
                continue
            }
            val step = STEP.find(line)
            val bullet = BULLET.find(line)
            val heading = HEADING.find(line) ?: BOLD_LINE.find(line)
            when {
                line.isBlank() || RULE.matches(line) -> Unit
                heading != null -> blocks += AnswerBlock.Heading(title(heading.groupValues[1].replace("**", "")))
                step != null -> blocks += AnswerBlock.Item(step.groupValues[2].toInt(), step.groupValues[3], level(step.groupValues[1]))
                bullet != null -> blocks += AnswerBlock.Item(null, bullet.groupValues[2], level(bullet.groupValues[1]))
                else -> addText(blocks, line, joins = at > 0 && lines[at - 1].isNotBlank())
            }
            at++
        }
        return blocks
    }

    /** Small models copy the explanation of a title behind it. */
    private fun title(text: String): String = if (text.length > LONG_TITLE) text.split(" - ", " – ", ": ").first().trim() else text.trim()

    private fun addText(blocks: MutableList<AnswerBlock>, line: String, joins: Boolean = false) {
        val last = blocks.lastOrNull()
        if (joins && last is AnswerBlock.Text) blocks[blocks.lastIndex] = AnswerBlock.Text("${last.text}\n${line.trim()}") else blocks += AnswerBlock.Text(line.trim())
    }

    private fun level(indent: String) = (indent.replace("\t", "  ").length / 2).coerceAtMost(2)

    private fun isRow(line: String) = line.trim().let { it.startsWith("|") && it.count { char -> char == '|' } >= 2 }

    private fun table(lines: List<String>): AnswerBlock.Table? {
        val rows = lines.filterNot(RULE::matches).map(::cells)
        // While the answer is being written, the first row stands alone for a moment.
        if (rows.isEmpty()) return null
        val columns = rows.first().size
        if (columns < 2) return null
        return AnswerBlock.Table(rows.first(), rows.drop(1).map { row -> List(columns) { row.getOrNull(it).orEmpty() } }.filter { row -> row.any { it.any(Char::isLetterOrDigit) } })
    }

    private fun cells(line: String) = line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.replace("<br>", " ").trim() }
}
