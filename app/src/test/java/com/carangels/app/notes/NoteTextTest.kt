package com.carangels.app.notes

import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTextTest {
    @Test fun `the form is read back`() {
        val note = NoteText.parse(
            """
            TITLE: "Front brake pad replacement"
            SUMMARY:
            The pads are worn [1]. Fit new ones.
            PARTS:
            - Brake pads
            * Caliper bolts, **50 Nm**
            STEPS:
            1. Loosen the wheel nuts.
            2) Lift the car.
            SAFETY:
            NONE
            """.trimIndent(),
        )
        assertEquals("Front brake pad replacement", note.title)
        assertEquals(listOf("The pads are worn. Fit new ones."), note.parts[NotePart.SUMMARY])
        assertEquals(listOf("Brake pads", "Caliper bolts, 50 Nm"), note.parts[NotePart.PARTS])
        assertEquals(listOf("Loosen the wheel nuts.", "Lift the car."), note.parts[NotePart.STEPS])
        assertEquals(null, note.parts[NotePart.SAFETY])
    }

    @Test fun `translated headings and bold marks are understood`() {
        val note = NoteText.parse("**TITRE :** Vidange moteur\n**RÉSUMÉ :** Il faut vidanger.\n## ÉTAPES :\n1. Chauffer le moteur.\n**SÉCURITÉ:**\n- Gants")
        assertEquals("Vidange moteur", note.title)
        assertEquals(setOf(NotePart.SUMMARY, NotePart.STEPS, NotePart.SAFETY), note.parts.keys)
        assertEquals("Ölwechsel", NoteText.parse("TITEL: Ölwechsel\nZUSAMMENFASSUNG: Öl alt.").title)
    }

    @Test fun `a heading written as a list line still starts its part`() {
        val note = NoteText.parse("TITEL: Ölwechsel\nTEILE:\n- Öl: SAE 20W-50\n- TOOL: Schlüssel\n- STEP:\n- Motor warm laufen lassen\n- Teil 3: Filter wechseln\n- SCHRITT:\n- Öl ablassen")
        assertEquals(listOf("Öl: SAE 20W-50", "Schlüssel"), note.parts[NotePart.PARTS])
        assertEquals(listOf("Motor warm laufen lassen", "Teil 3: Filter wechseln", "Öl ablassen"), note.parts[NotePart.STEPS])
    }

    @Test fun `text after the precautions is left out`() {
        val note = NoteText.parse("TITLE: Oil change\nSUMMARY:\nOld oil.\n\nSAFETY:\n\n- Wear gloves.\n\n- Support the car.\n\n**Conversation in English:**\nOwner: Which oil?\n1. Drain it.")
        assertEquals(listOf("Wear gloves.", "Support the car."), note.parts[NotePart.SAFETY])
        assertEquals(setOf(NotePart.SUMMARY, NotePart.SAFETY), note.parts.keys)
    }

    @Test fun `an answer without the form is kept as the summary`() {
        val note = NoteText.parse("Change the oil.\nUse a new filter.")
        assertEquals("", note.title)
        assertEquals(listOf("Change the oil.", "Use a new filter."), note.parts[NotePart.SUMMARY])
        assertTrue(NoteText.parse("  \n").parts.isEmpty())
    }

    @Test fun `figures that the conversation does not give are named`() {
        val source = "Tighten to 50 Nm. Gap 0.30 mm. Every 3,000 miles. Use 8.5 litres."
        fun check(text: String) = NoteText.unsupportedFigures(NoteText("", mapOf(NotePart.PARTS to listOf(text))), source)
        assertEquals(emptyList<String>(), check("50 Nm, 0,3 mm, alle 3.000 Meilen, 8,5 l, 2 Schrauben"))
        assertEquals(listOf("55", "0.35"), check("55 Nm, 0.35 mm"))
        assertEquals(listOf("30 000"), check("30 000 miles"))
    }

    @Test fun `a long conversation keeps its newest messages`() {
        fun message(id: Long, role: ChatRole, text: String) = ChatMessage(id, 1, role, text, id)
        val short = listOf(message(1, ChatRole.OWNER, "Which oil?"), message(2, ChatRole.ASSISTANT, "20W-50 [1], see [2, 3]."))
        assertEquals("Owner: Which oil?\n\nAssistant: 20W-50, see." to true, NoteText.conversation(short))

        val long = (1L..10L).map { message(it, if (it % 2 == 1L) ChatRole.OWNER else ChatRole.ASSISTANT, "$it ".repeat(600)) }
        val (text, complete) = NoteText.conversation(long)
        assertFalse(complete)
        assertTrue(text.length < 6_100)
        assertTrue(text.substringAfterLast("Assistant: ").startsWith("10 10"))
    }
}
