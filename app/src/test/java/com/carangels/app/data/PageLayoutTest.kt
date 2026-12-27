package com.carangels.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLayoutTest {
    private fun piece(text: String, left: Int, line: Int, width: Int = text.length * 6) = TextLine(text, left, line * 20, left + width, line * 20 + 12)

    @Test fun `two columns are read one after the other`() {
        val left = (0 until 7).map { piece("left side sentence number $it here", 40, it + 2, 230) }
        val right = (0 until 7).map { piece("right side sentence number $it here", 310, it + 2, 230) }
        val title = piece("THE COOLING SYSTEM OF THIS CAR", 150, 0, 300)
        val pieces = (left + right + title).shuffled(java.util.Random(1))
        assertNotNull(PageLayout.gutter(pieces))
        val text = PageLayout.text(pieces)
        assertTrue(text, text.startsWith("THE COOLING SYSTEM"))
        assertTrue(text, text.indexOf("left side sentence number 6") < text.indexOf("right side sentence number 0"))
    }

    @Test fun `ticks of a service chart stay below their distance`() {
        val pieces = listOf(piece("Miles", 40, 0), piece("3,000", 250, 0, 40), piece("6,000", 320, 0, 40), piece("12,000", 390, 0, 40)) +
            listOf(piece("Change engine oil", 40, 1), piece("x", 268, 1), piece("x", 338, 1), piece("x", 408, 1)) +
            listOf(piece("Replace spark plugs", 40, 2), piece("x", 408, 2))
        assertNull("A table is no page with two columns", PageLayout.gutter(pieces))
        assertEquals("Miles | 3,000 | 6,000 | 12,000\nChange engine oil | x | x | x\nReplace spark plugs | – | – | x", PageLayout.text(pieces))
    }

    @Test fun `columns above a table are found, and the table stays a table`() {
        val pieces = listOf(piece("SERVICE SHEET FOR ALL CARS", 180, 0, 260), piece("FRONT WHEEL", 40, 1), piece("BRAKE CALIPER", 320, 1)) +
            (0 until 6).flatMap { listOf(piece("wheel nuts sentence number $it here", 40, it + 2, 230), piece("bleed nipple sentence number $it here", 320, it + 2, 230)) } +
            listOf(piece("Front tyres", 40, 10), piece("2.1 bar", 250, 10), piece("Miles", 40, 11), piece("3,000", 250, 11, 40), piece("6,000", 320, 11, 40), piece("9,000", 390, 11, 40)) +
            listOf(piece("Check the steering joints", 40, 12), piece("X", 335, 12))
        val lines = PageLayout.text(pieces.shuffled(java.util.Random(2))).lines()
        assertEquals("SERVICE SHEET FOR ALL CARS", lines[0])
        assertEquals("FRONT WHEEL", lines[1])
        assertEquals("BRAKE CALIPER", lines[8])
        assertEquals(listOf("Front tyres | 2.1 bar", "Miles | 3,000 | 6,000 | 9,000", "Check the steering joints | – | X | –"), lines.takeLast(3))
        assertTrue(lines.none { "wheel nuts" in it && "bleed" in it })
    }

    @Test fun `a table with short cells is never cut into columns`() {
        val pieces = (0 until 8).flatMap { listOf(piece("Bolt number $it", 40, it), piece("${it * 10 + 5} Nm", 320, it)) }
        assertEquals("Bolt number 3 | 35 Nm", PageLayout.text(pieces).lines()[3])
        assertTrue(!PageLayout.hasColumns(pieces))
    }

    @Test fun `name and value share a line, and nothing is fine too`() {
        assertEquals("Wheel nuts | 130 Nm", PageLayout.text(listOf(piece("130 Nm", 300, 1), piece("Wheel nuts", 40, 1))))
        assertEquals("", PageLayout.text(emptyList()))
    }
}
