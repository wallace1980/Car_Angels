package com.carangels.app.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualValuesTest {
    private val manual = ManualValues(
        listOf("TIGHTENING TORQUES\nCaliper bolts (C) 70 Nm\nWheel nuts: 130 Nm\nHub nut 70 N·m", "Fit the disc. Minimum disc thickness is 19 mm. Tighten the plug to 25 lb ft."),
    )

    @Test fun `names the bolt a torque belongs to`() {
        assertEquals("Wheel nuts", manual.nameOf("130 Nm"))
        assertEquals("Wheel nuts", manual.nameOf("130 N.m"))
        assertEquals("Tighten the plug", manual.nameOf("25 lbf ft"))
        assertEquals("Minimum disc thickness", manual.nameOf("19mm"))
    }

    @Test fun `lists all names of the same torque`() = assertEquals("Caliper bolts (C) / Hub nut", manual.nameOf("70 Nm"))

    @Test fun `prints the rows as they are in the manual`() = assertEquals(
        listOf(
            NoteRow("Caliper bolts (C)", "70 Nm"), NoteRow("Wheel nuts", "130 Nm"), NoteRow("Hub nut", "70 N·m"),
            NoteRow("Minimum disc thickness", "19 mm"), NoteRow("Tighten the plug", "25 lb ft"),
        ),
        manual.rows(limit = 10) { 0 },
    )

    @Test fun `a long table is cut to the rows about the job`() {
        val job = com.carangels.app.data.PageSearch.forQuestion("Comment changer les plaquettes, étrier et disque")
        assertEquals(listOf("Caliper bolts (C)", "Minimum disc thickness"), manual.rows(limit = 2, job::matches).map { it.name })
    }

    @Test fun `a value in two units is one row`() =
        assertEquals(listOf(NoteRow("Sump plug", "40 Nm / 30 lb ft")), ManualValues(listOf("Sump plug 40 Nm (30 lb ft)")).rows)

    @Test fun `a sentence over two lines keeps its value`() {
        val page = ManualValues(listOf("Lower the car until the tyre touches the\nground, then tighten the five wheel nuts\ncrosswise in two passes to 80 Nm.\nTighten the hose union to 14 Nm and the\nbleed nipple to 9 Nm but not any more.\nit weighs 20 kg"))
        assertEquals(listOf("Tighten the five wheel nuts crosswise in two passes", "Tighten the hose union", "Bleed nipple"), page.rows.map { it.name })
        assertEquals("Bleed nipple", page.nameOf("9 Nm"))
        assertTrue(page.contains("20 kg"))
        assertFalse(page.contains("90 Nm"))
    }

    @Test fun `does not know values that are not in the manual`() {
        assertNull(manual.nameOf("14 Nm"))
        assertNull(manual.nameOf("by hand"))
    }
}
