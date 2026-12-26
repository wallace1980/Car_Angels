package com.carangels.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PageRowsTest {
    private fun line(text: String, left: Int, top: Int, width: Int = text.length * 14) = TextLine(text, left, top, left + width, top + 30)

    @Test fun `each name gets the value printed beside it`() {
        val columns = listOf(line("TORQUES", 100, 0), line("Wheel nuts", 100, 50), line("Hose union", 100, 100), line("130 Nm", 500, 54), line("14 Nm", 500, 103))
        assertEquals("TORQUES\nWheel nuts 130 Nm\nHose union 14 Nm", PageRows.text(columns))
    }

    @Test fun `a row can have several values`() {
        val rows = listOf(line("Main jet", 100, 0), line("Idle jet", 100, 50), line("120", 400, 0), line("45", 400, 50), line("125", 600, 2), line("50", 600, 51))
        assertEquals("Main jet 120 125\nIdle jet 45 50", PageRows.text(rows))
    }

    @Test fun `two columns of ordinary text stay apart`() {
        val lines = listOf(line("Remove the wheel.", 100, 0), line("Lift the caliper.", 100, 50), line("Refit the wheel.", 700, 0), line("2 Tighten the nuts crosswise.", 700, 50))
        assertEquals(lines.joinToString("\n") { it.text }, PageRows.text(lines))
    }

    @Test fun `a value without a name stays where it was`() =
        assertEquals("12\nWheel nuts", PageRows.text(listOf(line("12", 500, 0), line("Wheel nuts", 100, 200))))
}
