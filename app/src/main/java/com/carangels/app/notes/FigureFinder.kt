package com.carangels.app.notes

import kotlin.math.max
import kotlin.math.min

/** A rectangle in pixels, with the right and bottom edges outside it. */
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun touches(other: Area) = left < other.right && other.left < right && top < other.bottom && other.top < bottom
    fun with(other: Area) = Area(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))
}

/**
 * Finds drawings and photos on a page of a manual, so a note can show the drawing without the text around it.
 *
 * The page is divided into small squares. Squares with ink that belong together form an area. An area is a figure when it
 * is large enough and has ink that is not text. This works for drawn, photographed and scanned pages alike.
 */
object FigureFinder {
    private const val COLUMNS = 90
    private const val DARK = 190

    /** A square counts as inked from this share of dark pixels. */
    private const val INKED = 0.012

    /**
     * @param pixels one colour per pixel, row by row
     * @param prose blocks of running text. They separate figures.
     * @param words all text. Labels inside a drawing stay part of it, but text alone is not a figure.
     * @return the figures, largest first. Empty when there is none, or when the page cannot be told apart from its background.
     */
    fun find(pixels: IntArray, width: Int, height: Int, prose: List<Area>, words: List<Area>, most: Int = 2): List<Area> {
        val cell = max(4, width / COLUMNS)
        val columns = (width + cell - 1) / cell
        val rows = (height + cell - 1) / cell
        val inProse = cover(prose, width, height)
        val inWords = cover(words, width, height)
        val ink = IntArray(columns * rows)
        val drawn = IntArray(columns * rows)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val at = y * width + x
                if (inProse[at] || light(pixels[at])) continue
                val square = y / cell * columns + x / cell
                ink[square]++
                if (!inWords[at]) drawn[square]++
            }
        }
        val enough = max(1, (cell * cell * INKED).toInt())
        val inked = BooleanArray(columns * rows) { ink[it] >= enough }
        if (inked.count { it } > columns * rows * 0.8) return emptyList()

        val found = mutableListOf<Area>()
        val seen = BooleanArray(columns * rows)
        for (start in inked.indices) {
            if (!inked[start] || seen[start]) continue
            var box = Area(columns, rows, 0, 0)
            var lines = 0
            val open = ArrayDeque(listOf(start))
            seen[start] = true
            while (open.isNotEmpty()) {
                val at = open.removeFirst()
                val column = at % columns
                val row = at / columns
                box = box.with(Area(column, row, column + 1, row + 1))
                if (drawn[at] >= enough) lines++
                // Two squares away still belongs together: drawings have gaps.
                for (r in max(0, row - 2)..min(rows - 1, row + 2)) for (c in max(0, column - 2)..min(columns - 1, column + 2)) {
                    val next = r * columns + c
                    if (inked[next] && !seen[next]) {
                        seen[next] = true
                        open += next
                    }
                }
            }
            val large = box.width >= columns * 0.2 && box.height >= rows * 0.08 && box.width * box.height >= columns * rows * 0.03
            // A frame around the whole page, or the dark edge of a scan.
            val wholePage = box.width > columns * 0.95 && box.height > rows * 0.9
            if (large && !wholePage && lines >= 12) found += box
        }
        return found.sortedByDescending { it.width * it.height }.take(most).map {
            Area(max(0, (it.left - 1) * cell), max(0, (it.top - 1) * cell), min(width, (it.right + 1) * cell), min(height, (it.bottom + 1) * cell))
        }
    }

    private fun light(color: Int): Boolean {
        val red = color shr 16 and 0xFF
        val green = color shr 8 and 0xFF
        val blue = color and 0xFF
        return (red * 3 + green * 6 + blue) / 10 > DARK
    }

    private fun cover(areas: List<Area>, width: Int, height: Int) = BooleanArray(width * height).also { covered ->
        for (area in areas) for (y in max(0, area.top) until min(height, area.bottom)) for (x in max(0, area.left) until min(width, area.right)) covered[y * width + x] = true
    }
}
