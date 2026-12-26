package com.carangels.app.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FigureFinderTest {
    private val width = 900
    private val height = 1270
    private val page = IntArray(width * height) { WHITE }

    /** Lines of text, drawn as rows of small marks. Returns where the text is, with the margin the app adds. */
    private fun write(area: Area): Area {
        for (y in area.top until area.bottom step 24) for (row in y until minOf(y + 12, area.bottom)) for (x in area.left until area.right step 8) for (i in 0 until 5) page[row * width + x + i] = BLACK
        return Area(area.left - 6, area.top - 6, area.right + 6, area.bottom + 6)
    }

    /** A box with a cross in it. */
    private fun draw(area: Area) {
        for (y in area.top until area.bottom) {
            val cross = area.left + (y - area.top) * area.width / area.height
            for (x in listOf(area.left, area.right - 3, cross.coerceAtMost(area.right - 3))) for (i in 0 until 3) page[y * width + x + i] = BLACK
        }
        for (x in area.left until area.right) for (y in listOf(area.top, area.bottom - 1, area.top + 1)) page[y * width + x] = BLACK
    }

    @Test fun aDrawingIsCutOutWithoutTheTextAroundIt() {
        val text = listOf(write(Area(80, 80, 820, 420)), write(Area(80, 900, 820, 1200)))
        val drawing = Area(200, 500, 700, 820)
        draw(drawing)
        val found = FigureFinder.find(page, width, height, prose = text, words = text).single()
        assertTrue(found.left in 170..200 && found.top in 470..500 && found.right in 700..730 && found.bottom in 820..850)
    }

    @Test fun twoDrawingsAreFoundLargestFirst() {
        draw(Area(100, 700, 800, 1100))
        draw(Area(100, 100, 500, 400))
        val found = FigureFinder.find(page, width, height, emptyList(), emptyList())
        assertEquals(2, found.size)
        assertTrue(found[0].top > 600 && found[1].top < 200)
    }

    @Test fun textAloneIsNotAFigure() {
        val list = write(Area(100, 100, 600, 700))
        // Short lines are not running text, so only the missing drawing gives them away.
        assertTrue(FigureFinder.find(page, width, height, prose = emptyList(), words = listOf(list)).isEmpty())
        assertTrue(FigureFinder.find(IntArray(width * height) { WHITE }, width, height, emptyList(), emptyList()).isEmpty())
    }

    @Test fun aGreyScanIsNotMistakenForOneDrawing() {
        assertTrue(FigureFinder.find(IntArray(width * height) { GREY }, width, height, emptyList(), emptyList()).isEmpty())
    }

    private companion object {
        const val WHITE = -0x1
        const val BLACK = -0x1000000
        const val GREY = -0x777778
    }
}
