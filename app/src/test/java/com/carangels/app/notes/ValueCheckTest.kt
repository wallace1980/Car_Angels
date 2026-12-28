package com.carangels.app.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValueCheckTest {
    private val check = ValueCheck(listOf("Caliper bolts 70 Nm (52 lb ft). Oil 8.5 litres. Fig. 12. Wear limit 3 mm.", "Torque in Nm | 14 | 130"))

    @Test fun `an invented torque is marked`() {
        assertEquals("Tighten to **25 lb-ft ⚠** with a 10 mm ⚠ socket.", check.mark("Tighten to **25 lb-ft** with a 10 mm socket."))
        assertEquals("12 Nm ⚠", check.mark("12 Nm"))
    }

    @Test fun `values of the sources stay as they are, also in another unit or spelling`() {
        for (known in listOf("70 Nm", "70,0 N·m", "52 lb-ft", "8,5 l", "130 Nm", "3 mm", "0.3 cm", "Fit 4 bolts.")) assertEquals(known, check.mark(known))
    }

    @Test fun `numbers in words count, and no value is marked twice`() {
        assertEquals("after 30 miles", ValueCheck(listOf("after a drive of about thirty miles")).mark("after 30 miles"))
        assertEquals("12 Nm ⚠", check.mark(check.mark("12 Nm")))
    }

    @Test fun `a range needs both ends`() {
        assertEquals("70-90 Nm ⚠", check.mark("70-90 Nm"))
        assertEquals("70-130 Nm", ValueCheck(listOf("70 Nm, 130 Nm")).mark("70-130 Nm"))
    }

    @Test fun `a value that is still being written is left alone`() {
        assertEquals("Tighten to 25 l", check.mark("Tighten to 25 l", finished = false))
        assertEquals("Tighten to 25 lb-ft ⚠ now", check.mark("Tighten to 25 lb-ft now", finished = false))
    }

    @Test fun `marked values are never drawn and do not reach a note`() {
        val answer = check.mark("| Part | Value |\n|---|---|\n| Caliper bolts | 70 Nm |\n| Wheel nuts | 130 Nm |\n| Hub nut | 200 Nm |")
        assertEquals(listOf("Caliper bolts", "Wheel nuts"), Sketches.of(answer).filterIsInstance<Sketch.Torques>().single().rows.map { it.name })
        assertTrue("200" !in ValueCheck.replaceMarked(answer, "?"))
    }

    @Test fun `a value written as a formula is checked too`() {
        assertEquals("Tighten to 20 Nm ⚠ and then 70 Nm.", check.mark("Tighten to $20 \\text{ Nm}$ and then $70\\text{ Nm}$."))
        assertEquals("| Oil_filter | 8.5 litres |", check.mark("| Oil\\_filter | $8.5 \\mathrm{litres}$ |"))
    }
}
