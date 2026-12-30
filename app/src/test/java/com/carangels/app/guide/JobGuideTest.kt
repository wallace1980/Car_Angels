package com.carangels.app.guide

import com.carangels.app.AppLanguage
import com.carangels.app.ai.CarPrompt
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import com.carangels.app.data.DocumentPage
import com.carangels.app.data.PageSearch
import com.carangels.app.data.Umlauts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class JobGuideTest {
    private val headings = JobCard.Headings("Before you start", "Tools", "Parts and fluids", "Values", "Step by step", "Final checks", "Part", "Value", "Source", "No values found.", "Numbers in brackets show the page.", "These steps fit any part.", "For this car", "These steps are those of the manual.")

    private val card = JobCard(
        title = "Change the engine oil", safety = listOf("Drain the oil warm."), tools = listOf("Drain pan", "Torque wrench"), parts = listOf("Engine oil: 8.5 l"),
        values = listOf(CardValue("Drain plug", "42 Nm", 2), CardValue("Engine oil", "20W-50", null)),
        steps = listOf("Warm the engine. Five minutes are enough.", "Open the drain plug [2]. Turn it anticlockwise.", "Fit a new filter."), checks = listOf("No leaks."),
    )

    @Test fun `a job card is read back as it was written`() {
        assertEquals(card, JobCard.read(card.markdown(headings), headings))
        val without = card.copy(values = emptyList(), title = "")
        assertEquals(without, JobCard.read(without.markdown(headings), headings))
        assertTrue("No values found." in without.markdown(headings))
        val general = card.copy(isGeneral = true)
        assertEquals(general, JobCard.read(general.markdown(headings), headings))
        assertFalse("Values can still come", "No values found." in without.markdown(headings, finished = false))
        val warned = card.copy(notices = listOf("Done before: 12 Mar 2024: new filter", "Look up the torque."))
        assertEquals(warned, JobCard.read(warned.markdown(headings), headings))
        assertNull(JobCard.read("## Steps\n1. Open it.\n2. Close it.\n3. Done.", headings))
    }

    private fun translations(language: AppLanguage) =
        Wording.read((File("src/main/assets/procedures/${language.tag}.txt").takeIf { it.exists() } ?: File("app/src/main/assets/procedures/${language.tag}.txt")).readText())

    private val library = Procedures.all + Procedures.GENERAL + Procedures.GENERAL_CARE

    @Test fun `every language has every procedure with every step`() {
        val wrong = mutableListOf<String>()
        for (language in AppLanguage.entries - AppLanguage.ENGLISH) {
            val all = translations(language)
            assertEquals("$language", library.map { it.key }.toSet(), all.keys)
            for (procedure in library) {
                val name = "$language ${procedure.key}"
                val there = all.getValue(procedure.key)
                val here = procedure.wording
                assertEquals(name, listOf(here.safety, here.tools, here.parts, here.checks).map { it.size }, listOf(there.safety, there.tools, there.parts, there.checks).map { it.size })
                assertEquals("$name stages", here.stages.size, there.stages.size)
                assertTrue(name, there.name.isEmpty() == procedure.isGeneral && '$' !in there.text)
                // A translation is not shorter than two thirds of the text, or something is missing.
                here.stages.zip(there.stages).forEachIndexed { index, (one, other) -> assertTrue("$name stage ${index + 1}", other.length > one.length * 2 / 3) }
                val numbers = Regex("\\d+")
                assertEquals("$name numbers", numbers.findAll(here.text).map { it.value }.sorted().toList(), numbers.findAll(there.text).map { it.value }.sorted().toList())
                // The name of the procedure in the app's language finds the same procedure.
                if (!procedure.isGeneral && Procedures.of(there.name) !== procedure) wrong += "$name: ${Procedures.of(there.name)?.key}"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun `what the model adds is read however it writes it`() {
        val read = GuideText.readAdditions(
            """
            STEP: Remove the drain plug (A) under the sump [1].
            **STEP 4:** Tighten the drain plug to 34 Nm [1].
            - Step 7: Fill in 8.5 litres of SAE 20W-50 [1].
            TOOL: Container for 9 litres [1]
            TOOL: 34 Nm
            TOOL:
            PART: Copper washer for the drain plug [1]
            ÉTAPE 8 : Cherchez des fuites [1].
            NOTHING
            Some other text.
            """.trimIndent(),
        )
        assertEquals(listOf("Remove the drain plug (A) under the sump [1].", "Tighten the drain plug to 34 Nm [1].", "Fill in 8.5 litres of SAE 20W-50 [1].", "Cherchez des fuites [1]."), read.steps)
        assertEquals(listOf("Container for 9 litres [1]"), read.tools)
        assertEquals(listOf("Copper washer for the drain plug [1]"), read.parts)
        assertTrue(GuideText.readAdditions("NOTHING").steps.isEmpty())
        assertTrue(GuideText.readAdditions("STEP: TOOL: Sump drain plug, PART: A, CLEARANCE: 34 Nm [1]").steps.isEmpty())
        assertEquals(1, GuideText.readAdditions("STEP: Refit the drain plug. Torque: 34 Nm [1]").steps.size)
    }

    private val manual = listOf(
        "Engine lubrication: changing the engine oil\n1. Place a container under the sump and remove the drain plug (A).\n3. Refit the drain plug with a new copper washer. Torque: 34 Nm.\n" +
            "4. Unscrew the centre bolt and withdraw the filter canister (B).\n5. Refill with SAE 20W-50. Capacity with filter: 8.5 litres.",
        "Wheels and tyres. Tighten the wheel nuts crosswise.",
    )

    @Test fun `only what a page says is added`() {
        val general = Procedures.of("Change the engine oil")!!.stages
        fun check(text: String, language: AppLanguage = AppLanguage.ENGLISH) = JobGuide.supported(text, manual, general, language)
        assertEquals("Withdraw the filter canister (B) after the centre bolt [1].", check("Withdraw the filter canister (B) after the centre bolt [1]."))
        assertEquals("The number was missing", "Withdraw the filter canister (B) after the centre bolt [1].", check("Withdraw the filter canister (B) after the centre bolt."))
        assertEquals("The number was wrong", "Withdraw the filter canister (B) after the centre bolt [1].", check("Withdraw the filter canister (B) after the centre bolt [2]."))
        assertNull("The page has another number", check("Oil filter canister EXAMPLE-123 [1]."))
        assertEquals("Capacity with filter: 8,5 litres [1].", check("Capacity with filter: 8,5 litres [1]."))
        assertNull("No page says it", check("Disconnect the turbocharger and its intercooler hoses [1]."))
        assertNull("The step says it already", check("Look at the dipstick and close the cap [1]."))
        assertEquals("Déposez le boîtier du filtre (B) après la vis centrale [1].", check("Déposez le boîtier du filtre (B) après la vis centrale [1].", AppLanguage.FRENCH))
    }

    /** The steps a manual gives, and the stage of the procedure each of them is about. */
    private fun places(stages: List<String>, steps: List<String>): List<Int?> {
        var before = 0
        return steps.map { step -> JobGuide.placeOf(step, stages, before)?.also { before = it } }
    }

    @Test fun `an addition goes to the step it is about`() {
        val procedure = Procedures.of("Change the engine oil")!!
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 7),
            places(
                procedure.stages,
                listOf(
                    "Place a container under the sump and remove the drain plug (A) [1].", "Allow the oil to drain for ten minutes [1].", "Refit the drain plug with a new copper washer and tighten it to 34 Nm [1].",
                    "Unscrew the centre bolt and withdraw the filter canister (B) [1].", "Fit a new element and sealing ring [1].", "Refill with SAE 20W-50 [1]. Capacity with filter: 8.5 litres.", "Run the engine and check for leaks [1].",
                ),
            ),
        )
        val french = translations(AppLanguage.FRENCH).getValue(procedure.key).stages.zip(procedure.stages) { one, other -> "$one\n$other" }
        assertEquals(
            listOf(1, 3, 4, 6, 7),
            places(
                french,
                listOf(
                    "Placez un bac sous le carter et retirez le bouchon de vidange (A) [1].", "Remontez le bouchon de vidange avec une rondelle en cuivre neuve et serrez-le à 34 Nm [1].", "Dévissez la vis centrale et retirez le boîtier du filtre (B) [1].",
                    "Remplissez avec 8,5 litres de SAE 20W-50 [1].", "Faites tourner le moteur et vérifiez l'absence de fuites [1].",
                ),
            ),
        )
        assertNull(JobGuide.placeOf("The clock is wound up.", procedure.stages, 0))
        val torques = procedure.stages.indices.filter { "torque" in procedure.stages[it] }
        assertEquals(3, JobGuide.placeOf("Refit the drain plug with a new copper washer", procedure.stages, null, torques))
    }

    @Test fun `only pages that say the same are cited, and once in a step`() {
        val pages = listOf("Refit the plug with a new copper washer and tighten it to 34 Nm.", "Contents of the workshop manual: engine, gearbox, rear axle.")
        assertEquals("Fit the plug with a new copper washer [1]. Turn it by hand first.", JobGuide.withoutWrong("Fit the plug with a new copper washer [1]. Turn it by hand first [2].", pages, AppLanguage.ENGLISH))
        assertEquals("Open it [1]. Drain it.", JobGuide.withoutRepeats("Open it [1]. Drain it [1]."))
    }

    @Test fun `values of a page about another job are not taken`() {
        val oil = "Changing the engine oil. Refit the drain plug with a new copper washer. Torque 34 Nm."
        assertTrue(JobGuide.isAboutAnother(oil, "Drain and flush the cooling system Change the coolant"))
        assertTrue(JobGuide.isAboutAnother(oil, "How do I replace the water pump"))
        assertFalse(JobGuide.isAboutAnother(oil, "Drain and refill the engine sump"))
        assertFalse(JobGuide.isAboutAnother("Cooling system. Capacity 18 litres. Inspect the water pump.", "How do I replace the water pump"))
        assertFalse("A list of torques is for every job", JobGuide.isAboutAnother("Tightening torques\nDrain plug: 42 Nm\nWheel nuts: 130 Nm", "Change the engine oil"))
    }

    @Test fun `the name of the job alone is no instruction`() {
        val job = "Drain and refill the gearbox Change the gearbox oil"
        assertTrue(JobGuide.isOnlyTheJob("Drain and refill the gearbox every 12,000 miles (20,000 km) [1]", job))
        assertTrue(JobGuide.isOnlyTheJob("Drain and refill the gearbox [1]", job))
        assertFalse(JobGuide.isOnlyTheJob("Refill the gearbox with 2.5 litres [1]", job))
        assertFalse(JobGuide.isOnlyTheJob("Drain the gearbox at the plug (A) [1]", job))
        assertFalse(JobGuide.isOnlyTheJob("Drain the gearbox while it is warm [1]", job))
    }

    @Test fun `citations of pages that do not exist are left out`() {
        assertEquals("Tighten it [1]. Look [2]. Done.", JobGuide.withoutUnknown("Tighten it [1, 7]. Look [2]. Done [9].", 2))
    }

    @Test fun `the model gets everything it needs`() {
        val task = GuideText.Task("Replace the fuel filter", "", "- Porsche 911", "[1] Manual, page 3\ntext", "")
        val text = GuideText.adapt(task, AppLanguage.GERMAN)
        for (part in listOf("Replace the fuel filter", "Porsche 911", "[1] Manual", "German")) assertTrue(part, part in text)
    }

    private fun page(text: String) = DocumentPage(0, "d", "c", 1, text, false)

    @Test fun `a page that explains the job counts more than a list that names it`() {
        val how = page("Changing the oil filter\n1. Remove the drain plug.\n2. Drain the oil.\n3. Unscrew the filter.\n4. Clean the face.\n5. Fit the new filter.\n6. Fill with oil.")
        val chart = page("Service every 3,000 miles\nChange engine oil every 3,000 miles\nCheck brakes every 3,000 miles\nReplace oil filter every 6,000 miles\nAdjust valves every 6,000 miles")
        val contents = page((1..12).joinToString("\n") { "Chapter $it about the oil .......... ${it * 10}" })
        assertTrue(JobPages.usefulness(how) > 1.2 && JobPages.usefulness(chart) < 0.8 && JobPages.usefulness(contents) < 0.5)
        assertEquals(1, JobPages.values("Oil drain plug: 42 Nm\nWheel nuts: 130 Nm", PageSearch.forQuestion("Change the engine oil sump drain plug")))
    }

    @Test fun `questions get the kind of answer they need`() {
        val kinds = mapOf(
            CarPrompt.Kind.JOB to listOf(
                "How do I change the engine oil?", "Replace the front brake pads", "Comment remplacer le filtre à air ?", "Vidange de la boîte", "¿Cómo cambio las bujías?", "Come si sostituisce la cinghia?",
                "Bremsen entlüften", "Wie wechsle ich den Ölfilter?", "I want to adjust the valves", "Give me the steps to remove the water pump",
                "How do I replace the radiator", "Comment démonter le radiateur ?", "Kühler ausbauen", "How do I remove the dashboard?",
            ),
            CarPrompt.Kind.FAULT to listOf(
                "The engine does not start", "Why does it overheat?", "There is a leak at the gearbox", "La voiture ne démarre pas", "Fuite d'huile sous le moteur", "El motor no arranca", "Il motore perde olio", "Der Motor springt nicht an", "The brakes squeal",
            ),
            CarPrompt.Kind.FACT to listOf("Which oil does it need?", "Quel couple pour les vis du frein avant", "Wie viel Öl braucht der Motor?"),
            CarPrompt.Kind.OTHER to listOf("What do you mean in step 5", "Comment faire l'étape 3 ?", "Where is the oil filter?", "Tell me about the cooling circuit", "Should I change the oil every year?", "Hello", "How do I do the other side?", "How do I start?", "Et comment remonter l'autre côté ?"),
        )
        for ((kind, questions) in kinds) for (question in questions) assertEquals(question, kind, CarPrompt.kind(question))
    }

    @Test fun `a short question goes on with the job before it`() {
        val before = "How do I replace the front brake pads?"
        assertTrue(before in CarPrompt.searchWords("And at the rear?", before))
        assertTrue(before in CarPrompt.searchWords("Explain step 4 in more detail", before))
        assertEquals("How do I change the engine oil?", CarPrompt.searchWords("How do I change the engine oil?", before))
        assertEquals("How do I replace the radiator?", CarPrompt.searchWords("How do I replace the radiator?", before))
        assertTrue(before in CarPrompt.searchWords("And the torque?", before))
        val answer = "## Steps\n" + (1..9).joinToString("\n") { "$it. Do the thing number $it with care." }
        val messages = listOf(ChatMessage(1, 1, ChatRole.OWNER, before, 1), ChatMessage(2, 1, ChatRole.ASSISTANT, answer, 2))
        val kept = CarPrompt.history(messages, question = "What do you mean in step 4?").last().text
        assertEquals("3. Do the thing number 3 with care.\n4. Do the thing number 4 with care.\n5. Do the thing number 5 with care.", kept)
    }

    @Test fun `a question about a step finds the job card it belongs to`() {
        fun message(id: Long, text: String) = ChatMessage(id, 1, if (id % 2 == 1L) ChatRole.OWNER else ChatRole.ASSISTANT, text, id)
        val messages = listOf(
            message(1, "Replace the water pump"), message(2, "# Replace the water pump\n\n1. Drain it.\n2. Free the pump, 34 Nm ⚠.\n3. Clean it."),
            message(3, "Explain step 2"), message(4, "It is stuck.\n1. Take the mallet.\n2. Tap the housing.\n3. Pull."),
        )
        assertEquals("3. Clean it.", CarPrompt.stepOf(messages, "And step 3?"))
        assertEquals("2. Free the pump, (see the manual).", CarPrompt.stepOf(messages, "What do you mean in step 2"))
        assertEquals("Replace the water pump", CarPrompt.jobOf(messages, "And step 3?"))
        assertNull(CarPrompt.stepOf(messages, "Explain step 9"))
        assertNull(CarPrompt.stepOf(messages, "Which oil?"))
        assertEquals(listOf(1L, 2L), CarPrompt.history(messages, question = "And step 3?").map { it.id })
    }

    @Test fun `only the part of a page about the job is used`() {
        val page = "ENGINE LUBRICATION\nUnscrew the centre bolt and withdraw the filter canister (B).\nDrain plug 34 Nm\nFRONT BRAKES\nWithdraw the split pins and lift out the brake pads.\nCaliper bolts 75 Nm\nTIGHTENING TORQUES\nWheel nuts 95 Nm"
        val brakes = JobPages.about(page, "Replace the brake pads")
        assertFalse(brakes, "canister" in brakes || "34 Nm" in brakes)
        assertTrue(brakes, "split pins" in brakes && "75 Nm" in brakes && "95 Nm" in brakes)
        val oil = JobPages.about(page, "Change the engine oil and the oil filter")
        assertTrue(oil, "canister" in oil && "split pins" !in oil)
        assertTrue("The page of the brakes also has their fluid", "split pins" in JobPages.about(page, "Change the brake fluid"))
        assertTrue("The pump is part of the cooling", "hose" in JobPages.about("COOLING SYSTEM\nTake the hose off.\nDrain it.", "Replace the water pump"))
        assertTrue("Oil and coolant are two jobs", "hose" !in JobPages.about("ENGINE OIL\nOpen the plug.\nDrain it.\nCOOLANT CHANGE\nTake the hose off.", "Change the engine oil"))
        assertTrue(JobPages.isContents("SAMPLE MANUAL\nContents\n1. Engine lubrication\n2. Front brakes"))
        assertFalse(JobPages.isContents(page))
    }

    @Test fun `a sentence of another page is not kept because of its bolts`() {
        val page = "FRONT BRAKES - EXPLODED VIEW\nI Brake disc 2 Brake pad 3 Caliper 4 Bolt\nWithdraw the split pins and lift out the brake pads.\nRenew the pads when the lining is under 3 mm."
        assertNull(JobGuide.supported("Unscrew the centre bolt and withdraw the filter canister (B) [1].", listOf(page), emptyList(), AppLanguage.ENGLISH))
        assertTrue(JobGuide.supported("Withdraw the split pins and lift out the brake pads [1].", listOf(page), emptyList(), AppLanguage.ENGLISH) != null)
        assertEquals("3 mm", Need.PAD_LIMIT.find(listOf(page), listOf(com.carangels.app.notes.ManualValues(listOf(page)).rows)).single().first.value)
    }

    @Test fun `taking apart never goes to a stage that puts together`() {
        val pads = Procedures.all.first { it.key == "BRAKE_PADS" }.stages
        assertTrue(JobGuide.placeOf("Withdraw the split pins and lift out the brake pads [1].", pads, null) in 2..3)
        assertTrue(checkNotNull(JobGuide.placeOf("Refit the pins and the split pins, with new brake pads.", pads, null)) in 6..7)
        val oil = Procedures.all.first { it.key == "ENGINE_OIL" }.stages
        assertTrue(checkNotNull(JobGuide.placeOf("Unscrew the centre bolt and withdraw the filter canister (B) [1].", oil, null)) == 4)
        assertTrue(JobGuide.isLabel("Brake disc 2 [1].") && JobGuide.isLabel("Brake disc [1]") && !JobGuide.isLabel("New copper washer [1]"))
    }

    @Test fun `a German question without umlauts finds its procedure`() {
        assertEquals("Wie wechsle ich Motoröl und Filter?", Umlauts.restore("Wie wechsle ich Motoroel und Filter?"))
        assertEquals("ENGINE_OIL", Procedures.of(Umlauts.restore("Wie wechsle ich Motoroel und Filter?"))?.key)
        assertEquals("Neue Steuerkette, Öl und Zündkerzen prüfen", Umlauts.restore("Neue Steuerkette, Oel und Zuendkerzen pruefen"))
        assertEquals("neue Schrauben von Noel", Umlauts.restore("neue Schrauben von Noel"))
    }

    @Test fun `a tool of the library is not added again in English`() {
        assertTrue(JobGuide.repeatsTool("Drehmom meantime (Torque wrench) [1].", Procedures.GENERAL.tools))
        assertFalse(JobGuide.repeatsTool("Abzieher (Churchill tool 18G 2)", Procedures.GENERAL.tools))
    }

    @Test fun `waiting for the oil belongs to draining it`() {
        val oil = Procedures.all.first { it.key == "ENGINE_OIL" }.stages
        assertEquals(2, JobGuide.placeOf("Allow the oil to drain for ten minutes [1].", oil, 6))
        val rows = listOf(com.carangels.app.notes.NoteRow("Capacity with filter", "8.5 litres"))
        assertEquals("8.5 litres", Need.OIL_QUANTITY.find(listOf(""), listOf(rows)).single().first.value)
    }

    @Test fun `a card with the steps of the manual says so and is read back`() {
        val card = JobCard("Window regulator", steps = listOf("Look at it.", "Undo the four screws (B) [1].", "Count the bolts."), checks = listOf("It moves."), values = listOf(CardValue("Four screws", "8 Nm", 1)), isOfManual = true)
        val text = card.markdown(headings)
        assertTrue("These steps are those of the manual." in text && "fit any part" !in text)
        assertEquals(card, JobCard.read(text, headings))
    }
}
