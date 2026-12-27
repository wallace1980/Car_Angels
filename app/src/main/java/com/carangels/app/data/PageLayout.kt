package com.carangels.app.data

import kotlin.math.abs

/**
 * Puts the text of a page in the order a person reads it. Manuals often print two columns, and tables whose cells only
 * make sense next to their heading. A PDF knows neither: it only says where each piece of text stands.
 */
object PageLayout {
    const val CELL = " | "

    /** Stands for an empty cell, so a tick stays below its own heading. */
    const val EMPTY = "–"
    private const val PROSE_WORDS = 4
    private const val BLOCK_LINES = 4

    private class Row(val pieces: List<TextLine>) {
        val top = pieces.minOf { it.top }
        val bottom = pieces.maxOf { it.bottom }
    }

    /** @param pieces text without large gaps inside, anywhere on the page */
    fun text(pieces: List<TextLine>): String {
        val filled = pieces.filter { it.text.isNotBlank() }
        if (filled.isEmpty()) return ""
        val gutter = gutter(filled) ?: return textWithBlock(filled)
        // Titles over both columns divide the page into parts. In each part the left column comes first.
        val across = filled.filter { it.left < gutter && it.right > gutter }.sortedBy { it.top }
        val parts = mutableListOf<String>()
        var from = Int.MIN_VALUE
        for (title in across + null) {
            val until = title?.top ?: Int.MAX_VALUE
            val inside = filled.filter { it !in across && it.top in from until until }
            parts += rows(inside.filter { it.right <= gutter })
            parts += rows(inside.filter { it.left >= gutter })
            title?.let { parts += it.text.trim() }
            from = until
        }
        return parts.filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** Whether the page has two columns of running text, all over it or in a part of it. */
    fun hasColumns(pieces: List<TextLine>): Boolean = pieces.isNotEmpty() && (gutter(pieces) != null || block(pieces) != null)

    /** A page that has two columns above, below or between tables. */
    private fun textWithBlock(pieces: List<TextLine>): String {
        val block = block(pieces) ?: return rows(pieces)
        val inside = pieces.filter { it.middle in block.top..block.bottom }
        return listOf(
            text(pieces.filter { it.middle < block.top }),
            rows(inside.filter { it.right <= block.gutter }),
            rows(inside.filter { it.left >= block.gutter }),
            text(pieces.filter { it.middle > block.bottom }),
        ).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private class Block(val top: Int, val bottom: Int, val gutter: Int, val prose: Int)

    /** The largest part of the page where sentences stand on both sides of an empty strip. */
    private fun block(pieces: List<TextLine>): Block? {
        val left = pieces.minOf { it.left }
        val width = pieces.maxOf { it.right } - left
        val rows = grouped(pieces)
        return (35..65).map { left + width * it / 100 }.flatMap { x -> blocks(rows, x) }.maxWithOrNull(compareBy({ it.prose }, { -abs(it.gutter - left - width / 2) }))
    }

    private fun blocks(rows: List<Row>, x: Int): List<Block> {
        val found = mutableListOf<Block>()
        var run = mutableListOf<Row>()
        fun close() {
            val first = run.indexOfFirst { row -> row.pieces.any(::isProse) }
            val last = run.indexOfLast { row -> row.pieces.any(::isProse) }
            if (first >= 0) {
                val body = run.subList(first, last + 1)
                val all = body.flatMap { it.pieces }
                val prose = all.filter(::isProse)
                if (prose.count { it.right <= x } >= BLOCK_LINES && prose.count { it.left >= x } >= BLOCK_LINES && prose.size * 5 >= all.size * 3) {
                    // The titles of the two columns stand right above them.
                    val title = run.getOrNull(first - 1)?.takeIf { it.pieces.size == 2 && body.first().top - it.bottom < (it.bottom - it.top) * 2 }
                    found += Block((title ?: body.first()).top, body.last().bottom, x, prose.size)
                }
            }
            run = mutableListOf()
        }
        for (row in rows) {
            val crosses = row.pieces.any { it.left < x && it.right > x }
            val isTable = row.pieces.size > 2 || row.pieces.count { it.right <= x } > 1
            if (crosses || isTable) close() else run += row
        }
        close()
        return found
    }

    /** A table over the whole width would be torn apart by columns. */
    private fun hasTable(rows: List<Row>) = rows.count { it.pieces.size > 2 } >= 2 || rows.any { row -> columnsOf(row.pieces.sortedBy { it.left }) != null }

    private fun isProse(piece: TextLine) = piece.text.trim().split(' ').size >= PROSE_WORDS

    private val TextLine.middle get() = (top + bottom) / 2

    /** The empty strip between two columns of running text, or null when the page has only one. */
    fun gutter(pieces: List<TextLine>): Int? {
        val left = pieces.minOf { it.left }
        val width = pieces.maxOf { it.right } - left
        if (width <= 0 || hasTable(grouped(pieces))) return null
        fun prose(side: List<TextLine>) = side.count(::isProse)
        return (35..65).map { left + width * it / 100 }
            .filter { x ->
                val crossing = pieces.count { it.left < x && it.right > x }
                val before = pieces.filter { it.right <= x }
                val after = pieces.filter { it.left >= x }
                // In a table the text beside the names is short. Two columns both hold sentences.
                crossing <= pieces.size / 8 && prose(before) >= 5 && prose(after) >= 5 &&
                    prose(before) * 2 >= before.size && prose(after) * 2 >= after.size
            }
            .minByOrNull { x -> abs(x - (left + width / 2)) }
    }

    private fun grouped(pieces: List<TextLine>): List<Row> {
        val rows = mutableListOf<Row>()
        var open = mutableListOf<TextLine>()
        for (piece in pieces.sortedBy { it.top + it.bottom }) {
            val last = open.lastOrNull()
            val same = last != null && minOf(last.bottom, piece.bottom) - maxOf(last.top, piece.top) > minOf(last.height, piece.height) / 2
            if (!same && open.isNotEmpty()) {
                rows += Row(open)
                open = mutableListOf()
            }
            open += piece
        }
        if (open.isNotEmpty()) rows += Row(open)
        return rows
    }

    private fun rows(pieces: List<TextLine>): String {
        val rows = grouped(pieces)
        val lines = StringBuilder()
        var columns: List<IntRange>? = null
        var before: Row? = null
        for (row in rows) {
            val cells = row.pieces.sortedBy { it.left }
            val gap = before?.let { row.top - it.bottom } ?: 0
            if (gap > (row.bottom - row.top) * 4) columns = null
            val heading = columnsOf(cells)
            if (heading != null) columns = heading
            val grid = columns
            lines.append(if (grid != null && heading == null && cells.size > 1) align(cells, grid) else cells.joinToString(CELL) { it.text.trim() }).append('\n')
            before = row
        }
        return lines.toString().trimEnd()
    }

    /** The places of the columns when this row is the heading of a table with distances or months, as in service charts. */
    private fun columnsOf(cells: List<TextLine>): List<IntRange>? {
        val numbers = cells.filter { cell -> cell.text.count(Char::isDigit).let { it >= 1 && it * 2 >= cell.text.count(Char::isLetterOrDigit) } }
        if (numbers.size < 3 || numbers.size < cells.size - 2) return null
        val centres = numbers.map { (it.left + it.right) / 2 }
        val half = centres.zipWithNext { a, b -> b - a }.min() / 2
        return centres.map { it - half..it + half }
    }

    private fun align(cells: List<TextLine>, columns: List<IntRange>): String {
        val names = cells.filter { (it.left + it.right) / 2 < columns.first().first }
        val rest = cells - names.toSet()
        if (names.isEmpty() || rest.any { cell -> columns.none { (cell.left + cell.right) / 2 in it } }) return cells.joinToString(CELL) { it.text.trim() }
        return (listOf(names.joinToString(" ") { it.text.trim() }) + columns.map { column ->
            rest.filter { (it.left + it.right) / 2 in column }.joinToString(" ") { it.text.trim() }.ifEmpty { EMPTY }
        }).joinToString(CELL)
    }
}
