package com.carangels.app.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchTest {
    private val answer = """
        ## Steps
        1. Fit the caliper and tighten the **caliper bolts** to 70 Nm [1].
        2. Fit the wheel. Tighten the five wheel nuts crosswise to 130 Nm.

        ## Values
        | Part | Value | Source |
        |---|---|---|
        | Caliper bolts | 70 Nm | [1] |
        | Wheel nuts | 130 Nm | [1] |
        | Hose union | 14 Nm | [2] |
    """.trimIndent()

    @Test fun `an answer is split into headings, steps and tables`() {
        val blocks = AnswerBlocks.of(answer)
        assertEquals(listOf("Steps", "Values"), blocks.filterIsInstance<AnswerBlock.Heading>().map { it.text })
        assertEquals(listOf(1, 2), blocks.filterIsInstance<AnswerBlock.Item>().map { it.number })
        val table = blocks.filterIsInstance<AnswerBlock.Table>().single()
        assertEquals(listOf("Part", "Value", "Source"), table.header)
        assertEquals(listOf("Hose union", "14 Nm", "[2]"), table.rows.last())
    }

    @Test fun `plain text stays one block and an unfinished table does no harm`() {
        assertEquals(listOf<AnswerBlock>(AnswerBlock.Text("The oil is SAE 20W-50.\nUse 8.5 litres.")), AnswerBlocks.of("The oil is SAE 20W-50.\nUse 8.5 litres."))
        for (end in 1..answer.length) AnswerBlocks.of(answer.take(end))
    }

    @Test fun `torques and the wheel are drawn from the values of the answer`() {
        val sketches = Sketches.of(answer)
        val wheel = sketches.filterIsInstance<Sketch.WheelNuts>().single()
        assertEquals(5, wheel.order.size)
        assertEquals("130 Nm", wheel.torque)
        assertEquals(listOf("Caliper bolts", "Wheel nuts", "Hose union"), sketches.filterIsInstance<Sketch.Torques>().single().rows.map { it.name })
    }

    @Test fun `each nut is followed by one that is not its neighbour`() {
        for ((count, word) in listOf(4 to "four", 5 to "5", 6 to "six")) {
            val order = Sketches.of("Tighten the $word wheel nuts.").filterIsInstance<Sketch.WheelNuts>().single().order
            assertEquals((0 until count).toList(), order.sorted())
            if (count > 3) assertTrue(order.zipWithNext().filterIndexed { index, _ -> index % 2 == 0 }.all { (a, b) -> (a - b).mod(count) !in listOf(1, count - 1) })
        }
    }

    @Test fun `tyre pressures, gaps and quantities are recognised in other languages`() {
        val tyres = Sketches.of("Pression des pneus\n- Avant : 2,1 bar\n- Arrière : 2,3 bar").filterIsInstance<Sketch.TyrePressures>().single()
        assertEquals("2,1 bar" to "2,3 bar", tyres.front to tyres.rear)
        val gap = Sketches.of("| Teil | Wert |\n|---|---|\n| Elektrodenabstand Zündkerze | 0,7 mm |").filterIsInstance<Sketch.Gaps>().single()
        assertEquals("0,7 mm", gap.rows.single().value)
        val fluids = Sketches.of("| Fluid | Quantity |\n|---|---|\n| Engine oil | 8.5 litres |\n| Coolant | 18 l |").filterIsInstance<Sketch.Fluids>().single()
        assertEquals(listOf(8.5, 18.0), fluids.rows.map(Sketches::litres))
    }

    @Test fun `without values nothing is drawn`() {
        assertTrue(Sketches.of("The torque for the wheel is not in your documents.").isEmpty())
        assertTrue(Sketches.of("Tighten the bolts to 70 Nm.").isEmpty())
    }
}
