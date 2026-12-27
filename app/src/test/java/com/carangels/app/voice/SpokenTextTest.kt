package com.carangels.app.voice

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenTextTest {
    private val english = UnitWords("newton metres", "pound feet", "kilogram metres", "to", "not in your documents")

    private fun clean(text: String) = SpokenText.clean(text, english)

    @Test fun `a value nobody has checked is said to be one`() =
        assertEquals("Tighten it to 25 pound feet, not in your documents, now.", SpokenText.clean("Tighten it to 25 lb-ft ⚠ now.", english))

    @Test fun `leaves out what is only for the eye`() {
        assertEquals("Tighten the brake hose.", clean("* **Tighten** the `brake hose` [1, 3]."))
        assertEquals("Safety", clean("## Safety"))
        assertEquals("See the guide for more.", clean("See [the guide](https://example.com/a) for more https://example.com/b."))
        assertEquals("No source", clean("No source [N/A]"))
    }

    @Test fun `says units and ranges in words`() {
        assertEquals("Tighten to 14 newton metres.", clean("Tighten to 14 Nm."))
        assertEquals("14 newton metres (10 pound feet)", clean("14 N·m (10 ft-lb)"))
        assertEquals("10 to 12 newton metres", clean("10-12Nm"))
        assertEquals("gap 0.35 to 0.40 mm", clean("gap 0.35–0.40 mm"))
        assertEquals("1,4 kilogram metres", clean("1,4 mkg"))
    }

    @Test fun `does not touch part numbers, models and ordinary words`() {
        listOf("Part 11-42-1 fits", "Use 10 kg more", "Turn 2 mounting bolts", "The 280 SL needs 12 V", "5 m of hose").forEach { assertEquals(it, clean(it)) }
    }

    @Test fun `reads a table row as a list`() =
        assertEquals("Bleed screw, 11 newton metres", clean("| Part | Torque |\n|---|---|\n| Bleed screw | 11 Nm |".lines().last()))

    @Test fun `skips the line under a table heading`() = assertEquals("", clean("|---|:---:|"))

    @Test fun `hands out each sentence once while the answer grows`() {
        val reader = SentenceReader()
        assertEquals(emptyList<String>(), reader.next("Loosen the nut to 14", false))
        assertEquals(emptyList<String>(), reader.next("Loosen the nut to 14.5 Nm.", false))
        assertEquals(listOf("Loosen the nut to 14.5 Nm."), reader.next("Loosen the nut to 14.5 Nm. Then", false))
        assertEquals(emptyList<String>(), reader.next("Loosen the nut to 14.5 Nm. Then lift", false))
        assertEquals(listOf(" Then lift it"), reader.next("Loosen the nut to 14.5 Nm. Then lift it", true))
        assertEquals(emptyList<String>(), reader.next("Loosen the nut to 14.5 Nm. Then lift it", true))
    }

    @Test fun `keeps step numbers and abbreviations with their sentence`() {
        val text = "1. Use a new washer, e.g. copper.\n2. Tighten to 25. Then check approx. 10 km later."
        assertEquals(
            listOf("1. Use a new washer, e.g. copper.", "2. Tighten to 25.", " Then check approx. 10 km later."),
            SentenceReader().next(text, true).filter { it.isNotBlank() }.map { it.trimEnd('\n') },
        )
    }

    @Test fun `prefers the owner's variant of a language`() {
        val tags = listOf("en-US", "fr-CA", "fr-FR")
        assertEquals("fr-FR", Listener.best(tags, Locale.forLanguageTag("fr-FR"))?.toLanguageTag())
        assertEquals("fr-CA", Listener.best(tags, Locale.forLanguageTag("fr-BE"))?.toLanguageTag())
        assertNull(Listener.best(tags, Locale.forLanguageTag("de-DE")))
    }
}
