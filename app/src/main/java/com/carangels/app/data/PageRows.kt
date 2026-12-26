package com.carangels.app.data

/** A line of text that OCR found, and where it stands on the page in pixels. */
data class TextLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
}

/**
 * Puts the rows of scanned tables together again. OCR reads a table one column after the other, so "Wheel nuts" and
 * "130 Nm" end up far apart, and the assistant could give a bolt the torque of its neighbour.
 */
object PageRows {
    private const val MAX_VALUE = 24
    private val VALUE = Regex("""^[~≈±<>+-]?\s?\d.*""")

    /** @param lines in the order OCR gives them. Only short values move, so columns of ordinary text stay as they are. */
    fun text(lines: List<TextLine>): String {
        val before = lines.map { line -> if (line.isValue) labelOf(line, lines) else null }
        fun rowOf(index: Int): Int = generateSequence(index) { before[it] }.last()
        return lines.indices.groupBy(::rowOf).toSortedMap()
            .map { (_, row) -> row.sortedBy { lines[it].left }.joinToString(" ") { lines[it].text.trim() } }
            .joinToString("\n")
    }

    private val TextLine.isValue get() = text.trim().length <= MAX_VALUE && VALUE.matches(text.trim())

    /** The nearest text to the left at the same height. */
    private fun labelOf(value: TextLine, lines: List<TextLine>): Int? = lines.indices
        .filter { index ->
            val line = lines[index]
            val overlap = minOf(line.bottom, value.bottom) - maxOf(line.top, value.top)
            line.left < value.left && line.right <= value.left + value.height && overlap * 2 >= minOf(line.height, value.height)
        }
        .maxByOrNull { lines[it].right }
}
