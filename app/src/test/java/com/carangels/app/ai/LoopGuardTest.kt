package com.carangels.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopGuardTest {
    /** Feeds a text in small pieces, as a model writes it. */
    private fun stream(text: String, guard: LoopGuard = LoopGuard()): String? {
        for (end in 5..text.length step 5) guard.check(text.take(end))?.let { return it }
        return null
    }

    @Test fun `a sentence that comes back is stopped and kept once`() {
        val kept = stream("The oil is SAE 20W-50. " + "Use a new filter each time you change it. ".repeat(40))
        assertNotNull(kept)
        assertTrue(kept!!, kept.startsWith("The oil is SAE 20W-50.") && kept.split("Use a new filter").size <= 3)
    }

    @Test fun `single words and signs without end are stopped`() {
        assertNotNull(stream("Yes. " + "oil ".repeat(100)))
        assertNotNull(stream("Yes. " + "!".repeat(600)))
    }

    @Test fun `a list that repeats its lines is stopped`() {
        val round = "Check the oil level first\nLook at the brake fluid too\nInspect the fan belt closely\n"
        val answer = (1..6).joinToString("") { round.lines().filter(String::isNotEmpty).joinToString("\n", postfix = "\n") { line -> "- $line" } }
        val kept = checkNotNull(stream("Do this:\n$answer"))
        assertEquals(1, Regex("Check the oil level").findAll(kept).count())
    }

    @Test fun `a list that only counts up is stopped`() = assertNotNull(stream((1..60).joinToString("\n") { "$it. Tighten the bolt number $it" }))

    @Test fun `an answer that never ends is cut after a sentence`() {
        val words = (1..3000).joinToString(" ") { "word${it * 7919 % 10007}${if (it % 12 == 0) "." else ""}" }
        val kept = checkNotNull(stream(words))
        assertTrue(kept.length <= LoopGuard.LONGEST_ANSWER && kept.endsWith("."))
    }

    @Test fun `a good answer with a table and twelve similar steps passes`() {
        val steps = (1..12).joinToString("\n") { "$it. Loosen cylinder head nut $it a quarter turn" }
        val table = "| Part | Value | Source |\n|------|-------|--------|\n| Caliper bolts | 70 Nm | [1] |\n| Wheel nuts | 130 Nm | [1] |\n| Hose union | 14 Nm | [1] |"
        assertNull(stream("## Steps\n$steps\n\n## Values\n$table\n\n## Check\nPress the pedal. It must be firm."))
    }
}
