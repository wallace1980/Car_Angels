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

    @Test fun `parts and values become table rows, however the model writes them`() {
        val note = NoteText.parse(
            "GOAL: Fit new pads. Check the discs. Third sentence here.\nPARTS:\n- Brake pads | 4\n- Brake fluid: DOT 4\n- Grease\nTOOLS:\n- 17 mm socket.\n- Jack\n" +
                "VALUES:\n- Caliper bolts | 50 Nm\n- Wheel nuts – 70 lb ft\n- Disc thickness (12.5 mm)\n- Bleed screw | not given\nSTEPS:\n1. Tighten the hub nut to 200 Nm.\n2. Tighten the caliper bolts to 50 Nm.",
        )
        assertEquals("Fit new pads. Check the discs.", note.goal)
        assertEquals(listOf(NoteRow("Brake pads", "4"), NoteRow("Brake fluid", "DOT 4"), NoteRow("Grease", "")), note.rows(NotePart.PARTS))
        assertEquals(listOf("17 mm socket", "Jack"), note.tools)
        // The hub nut only stands in a step, so it is added. The caliper bolts are already there.
        assertEquals(
            listOf(NoteRow("Caliper bolts", "50 Nm"), NoteRow("Wheel nuts", "70 lb ft"), NoteRow("Disc thickness", "12.5 mm"), NoteRow("Step 1", "200 Nm")),
            note.values { "Step $it" },
        )
    }

    @Test fun `a part is not listed again as a tool`() {
        val note = NoteText.parse("PARTS:\n- Copper washer | new\n- Oil filter | EX-123\n- Drain plug | A\nTOOLS:\n- New copper washer\n- Oil filter (EX-123)\n- Wrench for the drain plug\n- Container")
        assertEquals(listOf("Wrench for the drain plug", "Container"), note.tools)
    }

    @Test fun `torques in different units can be compared`() {
        fun torque(value: String) = NoteRow("", value).torque
        assertEquals(50.0, torque("50 Nm")!!, 0.01)
        assertEquals(50.0, torque("50 N·m")!!, 0.01)
        assertEquals(94.9, torque("70 lb ft")!!, 0.1)
        assertEquals(94.9, torque("70 ft-lbs")!!, 0.1)
        assertEquals(98.1, torque("10 kgm")!!, 0.1)
        assertEquals(12.5, torque("12,5 Nm")!!, 0.01)
        assertEquals(null, torque("12.5 mm"))
        assertEquals(null, torque("DOT 4"))
    }

    @Test fun `gaps in inches are values`() {
        assertEquals(listOf("0.025 in"), NoteText.MEASURE.findAll("Set the gap to 0.025 in. Put 2 in the box.").map { it.value }.toList())
        assertEquals(listOf(NoteRow("Contact breaker gap", ".014 in")), ManualValues(listOf("Contact breaker gap: .014 in.")).rows)
        val check = ValueCheck(listOf("Plug gap 0.025 in."))
        assertEquals("Set it to 0.64 mm or .025 in.", check.mark("Set it to 0.64 mm or .025 in."))
        assertEquals("Set it to 0.80 mm ⚠.", check.mark("Set it to 0.80 mm."))
    }

    @Test fun `long steps become one instruction with details`() {
        val step = NoteText.parse("STEPS:\n1. Loosen the bolts, max. 5 mm. Hold the caliper with a wire. Do not stretch the hose!").steps.single()
        assertEquals(NoteStep("Loosen the bolts, max. 5 mm.", listOf("Hold the caliper with a wire.", "Do not stretch the hose!")), step)
        assertEquals(StepAction.LOOSEN, step.action)
        // Short words with a full stop do not end a sentence.
        assertEquals(1, NoteText.sentences("Use oil acc. Nr. Zwei for it.").size)
        assertEquals(1, NoteText.sentences("Tighten it to max. Do it by hand".replace("Do it", "Torque")).size)
        assertEquals("Short nouns do", 2, NoteText.sentences("The housing is full of oil. Make sure that the seal has come off.").size)
    }

    @Test fun `numbered lines without any heading are the steps`() {
        val note = NoteText.parse("Here is the note.\n1. Lift the car.\n2. Remove the wheel.")
        assertEquals(listOf("Lift the car.", "Remove the wheel."), note.steps.map { it.text })
        assertEquals("Here is the note.", note.goal)
    }

    @Test fun `the picture of a step follows its first verb in every language`() {
        val expected = mapOf(
            "Loosen the wheel nuts, then lift the car." to StepAction.LOOSEN,
            "Torque the bolts to 50 Nm" to StepAction.TIGHTEN,
            "Desserrer les écrous de roue" to StepAction.LOOSEN,
            "Serrer les écrous à 80 Nm" to StepAction.TIGHTEN,
            "Déposer la roue" to StepAction.REMOVE,
            "Vidanger l'huile" to StepAction.DRAIN,
            "Afloja las tuercas" to StepAction.LOOSEN,
            "Aprieta las tuercas" to StepAction.TIGHTEN,
            "Quita la rueda" to StepAction.REMOVE,
            "Svitare i dadi" to StepAction.LOOSEN,
            "Pulire il disco" to StepAction.CLEAN,
            "Sostituire il filtro" to StepAction.REPLACE,
            "Radmuttern lösen" to StepAction.LOOSEN,
            "Öl ablassen" to StepAction.DRAIN,
            "Bremsflüssigkeit prüfen" to StepAction.CHECK,
            "Bremsscheibe messen" to StepAction.MEASURE,
            "The quick fox" to StepAction.OTHER,
        )
        for ((step, action) in expected) assertEquals(step, action, StepAction.of(step))
    }

    @Test fun `values with units are found for bold print`() {
        val found = NoteText.MEASURE.findAll("Tighten to 50 Nm, gap 0.3–0.4 mm, 8,5 litres at 80 °C, 4 bolts, 3 large nuts").map { it.value }.toList()
        assertEquals(listOf("50 Nm", "0.3–0.4 mm", "8,5 litres", "80 °C"), found)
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

    @Test fun `the title does not repeat the car`() {
        fun title(text: String) = NoteText(text, emptyMap()).withoutCar(listOf("Porsche", "911 T", "Greta")).title
        assertEquals("Remplacement des plaquettes de frein", title("Remplacement des plaquettes de frein Porsche 911 T"))
        assertEquals("Oil change", title("Oil change for the 1970 Porsche 911 T"))
        assertEquals("Vidange d'huile moteur", title("Vidange d'huile moteur de la Porsche"))
        assertEquals("Porsche oil change", title("Porsche oil change"))
    }
}
