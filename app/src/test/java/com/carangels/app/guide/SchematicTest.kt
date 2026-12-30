package com.carangels.app.guide

import com.carangels.app.AppLanguage
import com.carangels.app.data.YearRange
import com.carangels.app.notes.ManualValues
import com.carangels.app.notes.StepFigures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SchematicTest {
    private fun asset(name: String) = (File("src/main/assets/$name").takeIf { it.exists() } ?: File("app/src/main/assets/$name")).readText()

    private val drawings = Schematic.read(asset("schematics/drawings.txt"))

    @Test fun `every place in a procedure has a drawing, and every drawing a place`() {
        val used = Procedures.library.flatMap { procedure ->
            Schematics.places(procedure.key).map { (stage, key) ->
                assertTrue("${procedure.key} has no stage $stage", stage in procedure.stages.indices)
                println("$key <- ${procedure.key} $stage: ${procedure.stages[stage].take(110)}")
                key
            }
        }.toSet()
        assertEquals(drawings.keys, used)
        assertTrue("Every job on one part has a drawing", Procedures.all.all { Schematics.places(it.key).isNotEmpty() })
    }

    @Test fun `every language explains every number of every drawing`() {
        for (language in AppLanguage.entries) {
            val words = SchematicWords.read(asset("schematics/${language.tag}.txt"))
            assertEquals("$language", drawings.keys, words.keys)
            for ((key, drawing) in drawings) {
                val numbers = drawing.shapes.filterIsInstance<Schematic.Number>().map { it.text }.toSet()
                val said = words.getValue(key)
                assertTrue("$language $key", said.title.isNotBlank() && (said.legend.map { it.first }.toSet() == numbers || said.legend.isEmpty() && said.notes.isNotEmpty()))
            }
        }
    }

    @Test fun `all shapes lie inside their drawing`() {
        for ((key, drawing) in drawings) for (shape in drawing.shapes) when (shape) {
            is Schematic.Number -> assertTrue("$key ${shape.text}", shape.x in 8f..312f && shape.y in 8f..drawing.height - 8f)
            is Schematic.Arrow -> assertTrue(key, listOf(shape.x, shape.toX).all { it in 0f..320f } && listOf(shape.y, shape.toY).all { it in 0f..drawing.height })
            else -> Unit
        }
    }

    @Test fun `the years of a manual`() {
        assertEquals(YearRange(2003, 2005), YearRange.of("Roadster_workshop_2003_2005"))
        assertEquals(YearRange(1997, 2002), YearRange.of("Roadster 1997–2002"))
        assertTrue(checkNotNull(YearRange.of("from 2003")).covers(2010))
        assertTrue(!checkNotNull(YearRange.of("modèles jusqu'en 1999")).covers(2002))
        assertNull("The year of printing", YearRange.of("Printed 1998"))
        assertNull("A part number", YearRange.of("Part 119972002"))
        assertNull(YearRange.of("Manual", "© 1997-2005 Publisher"))
        assertEquals(YearRange(1961, 1964), YearRange.of("Manual", "Series 1, 1961-1964 models\nText"))
    }

    @Test fun `values that a job needs are found or missing`() {
        fun found(need: Need, page: String) = need.find(listOf(page), listOf(ManualValues(listOf(page)).rows)).map { it.first.value }
        val page = "Sump plug: 34 Nm\nOil capacity 8.5 litres\nEngine oil SAE 20W-50\nWheel nuts 75 Nm\nInlet valve clearance 0.10 mm\nBrake fluid DOT 4\nTyre pressure front 2.1 bar\nTyre pressure rear 2.4 bar"
        assertEquals(listOf("34 Nm"), found(Need.DRAIN_PLUG, page))
        assertEquals(listOf("SAE 20W-50"), found(Need.OIL_GRADE, page))
        assertEquals(listOf("8.5 litres"), found(Need.OIL_QUANTITY, page))
        assertEquals(listOf("75 Nm"), found(Need.WHEEL_NUTS, page))
        assertEquals(listOf("0.10 mm"), found(Need.INLET_GAP, page))
        assertEquals(listOf("DOT 4"), found(Need.BRAKE_FLUID_TYPE, page))
        assertEquals(listOf("2.4 bar"), found(Need.PRESSURE_REAR, page))
        assertEquals("The torque of another bolt is never used", emptyList<String>(), found(Need.CALIPER_BOLTS, page))
        assertEquals(emptyList<String>(), found(Need.EXHAUST_GAP, page))
        assertEquals(listOf("34 Nm"), found(Need.DRAIN_PLUG, "Bouchon de vidange du carter : 34 Nm"))
        assertEquals(listOf("34 Nm"), found(Need.DRAIN_PLUG, "Ölablassschraube 34 Nm"))
        assertTrue(Procedures.all.filter { Need.of(it).isEmpty() }.map { it.key }.toString(), Procedures.all.filter { Need.of(it).isEmpty() }.map { it.key }.toSet() == setOf("AIR_FILTER", "FUEL_FILTER", "BATTERY", "CHASSIS_GREASE"))
    }

    @Test fun `letters of a drawing belong to the page that the step cites`() {
        val step = "Loosen the lock nut (B) [2]. Turn the screw (C) and the nut (7) [1, 2]. Close it."
        assertEquals(setOf(1, 2), StepFigures.cited(step))
        assertEquals(listOf("B", "C", "7"), StepFigures.letters(step, 2))
        assertEquals(listOf("C", "7"), StepFigures.letters(step, 1))
    }
}
