package com.carangels.app.learn

import com.carangels.app.AppLanguage
import com.carangels.app.data.Asked
import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.PageSearch
import com.carangels.app.data.StudyText
import com.carangels.app.data.TrainedTopic
import com.carangels.app.data.WebPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnTest {
    private val car = Car(id = "c", name = "Ada", make = "MG", model = "MGB", year = 1972, chassisNumber = "GHN5-123456", createdAt = 0)

    private fun asked(topic: String, answered: Boolean) = Asked(1, "c", "q", topic, answered, 0)

    // What to learn next

    @Test fun `every training goes on where the last one stopped`() {
        val first = Curriculum.plan(emptyList(), emptyList())
        assertEquals(Curriculum.topics.size, first.map { it.key }.toSet().size)
        val done = first.take(6).map { TrainedTopic("m", it.key, 1, 0) }
        val second = Curriculum.plan(done, emptyList())
        assertEquals(first[6], second.first())
        assertTrue(second.takeLast(6).map { it.key }.toSet() == done.map { it.topic }.toSet())
    }

    @Test fun `questions the documents did not answer are learned first`() {
        val plan = Curriculum.plan(emptyList(), listOf(asked("RUST", true), asked("HOSES", false), asked("", false)))
        assertEquals(listOf("HOSES", "RUST"), plan.take(2).map { it.key })
        // After enough rounds, the others have their turn.
        val later = Curriculum.plan(listOf(TrainedTopic("m", "HOSES", 3, 0)), listOf(asked("HOSES", false)))
        assertTrue(later.first().key != "HOSES")
    }

    @Test fun `only make, model and year of a car are searched for`() {
        val topic = Curriculum.topics.first()
        for (round in 0..11) {
            val lookup = Curriculum.lookup(topic, round, listOf(car))
            assertFalse(lookup.query, "Ada" in lookup.query || "GHN5" in lookup.query)
            assertEquals(round % 2 == 1, lookup.car != null)
            if (lookup.car != null) assertTrue(lookup.query, "MGB" in lookup.query)
        }
        assertEquals("A car without a make says nothing", null, Curriculum.lookup(topic, 1, listOf(car.copy(make = ""))).car)
    }

    @Test fun `a question finds its subject`() {
        assertEquals("OVERHEATING", Curriculum.keyOf("How do I diagnose an engine that overheats?"))
        assertEquals("", Curriculum.keyOf("Who won the race?"))
        assertTrue(Curriculum.topics.filter { it.label == null }.isNotEmpty())
    }

    // What counts as learned

    @Test fun `only a short list of pages is a judgement`() {
        assertEquals(setOf(1, 3), LessonText.judged("1, 3", 4))
        assertEquals(setOf(2), LessonText.judged("Page 2.", 4))
        assertEquals(emptySet<Int>(), LessonText.judged("0", 4))
        assertNull(LessonText.judged("5", 4))
        assertNull(LessonText.judged("none", 4))
        assertNull(LessonText.judged("The first page describes in much detail how all 4 wheels are removed", 4))
    }

    private val page = "Bleed the brakes one wheel after the other. Begin with the wheel that is furthest from the master cylinder. " +
        "Keep the fluid reservoir full, because air enters the system when it runs empty. Tighten the bleed screw to 10 Nm."

    @Test fun `rules need a source and hold no values`() {
        val answer = """
            RULE: Begin with the wheel furthest from the master cylinder.
            **RULE:** Keep the fluid reservoir full so that no air enters the system.
            RULE: Tighten the bleed screw to 10 Nm.
            RULE: Replace the camshaft and the timing chain at the same time.
            RULE: Start with the wheel furthest from the master cylinder.
            Here is some talk about brakes and the reservoir.
        """.trimIndent()
        assertEquals(
            listOf("Begin with the wheel furthest from the master cylinder.", "Keep the fluid reservoir full so that no air enters the system."),
            LessonText.readRules(answer, page, AppLanguage.ENGLISH),
        )
        assertTrue(LessonText.readRules("NOTHING", page, AppLanguage.ENGLISH).isEmpty())
    }

    @Test fun `a learned rule is only cited for what it says`() {
        val rule = WebPage("Battery care", "https://example.org", "Turn off all electrical parts and measure the current at the battery terminal.")
        val answer = "Check the manual [1]. Turn off all electrical parts first [2]. The camshaft is often worn [2].\n- Measure the current at the battery terminal [2]"
        assertEquals(
            "Check the manual [1]. Turn off all electrical parts first [2]. The camshaft is often worn.\n- Measure the current at the battery terminal [2]",
            LessonText.honest(answer, 1, listOf(rule), AppLanguage.ENGLISH),
        )
        assertEquals(answer, LessonText.honest(answer, 1, emptyList(), AppLanguage.ENGLISH))
    }

    @Test fun `a page cannot smuggle an address into a rule`() {
        assertTrue(LessonText.readRules("RULE: For the brakes and the master cylinder fluid visit www.example.com now.", page, AppLanguage.ENGLISH).isEmpty())
    }

    @Test fun `a description says only what the document shows`() {
        val manual = CarDocument("d", "c", "Brake manual", DocumentKind.PDF, "application/pdf", "d.pdf", 1, 0)
        fun read(answer: String) = LessonText.readDescription(answer, manual, page, AppLanguage.ENGLISH)
        assertEquals("How to bleed the brakes at each wheel, the master cylinder and the fluid reservoir.", read("How to bleed the brakes at each wheel, the master cylinder and the fluid reservoir."))
        assertEquals("", read("Wiring of the radio, the clock and the electric windows in the doors."))
    }

    // What the owner says

    @Test fun `statements of the owner are kept word for word and questions are not`() {
        assertEquals(listOf("I replaced the water pump last week."), LessonText.told("I replaced the water pump last week. What should I check now?", car))
        assertEquals(listOf("J'ai remplacé la pompe à eau en mars."), LessonText.told("J'ai remplacé la pompe à eau en mars. Que faut-il vérifier ?", car))
        assertEquals(listOf("Ich habe die Kupplung erneuert."), LessonText.told("Ich habe die Kupplung erneuert. Was prüfe ich jetzt?", car))
        assertEquals(listOf("He cambiado el embrague."), LessonText.told("He cambiado el embrague. ¿Qué reviso?", car))
        assertEquals(listOf("Ho cambiato la frizione ieri."), LessonText.told("Ho cambiato la frizione ieri. Cosa controllo?", car))
        assertEquals(listOf("I replaced the clutch in May."), LessonText.told("I replaced the clutch in May. How do I bleed it?", car))
        // It begins like the question word "was".
        assertEquals(listOf("Wasserpumpe und Thermostat, die ich habe, sind neu."), LessonText.told("Wasserpumpe und Thermostat, die ich habe, sind neu.", car))
        for (question in listOf("Erklären Sie mir, wie ich habe messen sollen", "Expliquez ma panne de démarrage", "Kannst du mein Getriebe prüfen", "Zeige mir mein Handbuch")) assertEquals(question, emptyList<String>(), LessonText.told(question, car))
        assertTrue(LessonText.told("How do I set the points?", car).isEmpty())
        assertTrue(LessonText.told("Bleed the brakes", car).isEmpty())
    }

    @Test fun `what is told does not hide what is asked`() {
        assertEquals("Why does the battery drain over night?", LessonText.asking("I fitted a new alternator in May. Why does the battery drain over night?"))
        assertEquals("¿Por qué no carga?", LessonText.asking("He cambiado la batería. ¿Por qué no carga?"))
        assertEquals("My car smokes.", LessonText.asking("My car smokes."))
    }

    @Test fun `numbers that identify the car or a person are never kept`() {
        for (said in listOf(
            "My car has the chassis number GHN5 123456.", "My engine is number 18V-581-F.", "My car is a WP0ZZZ99ZTS392124 from Stuttgart.",
            "My mechanic is on +44 20 7946 0958.", "My mail is owner@example.org for the invoice.",
        )) assertEquals(said, emptyList<String>(), LessonText.told(said, car, secrets = listOf("18V581F")))
    }

    @Test fun `two questions are alike when they ask for the same thing`() {
        val one = PageSearch.forQuestion("How do I bleed the front brakes?")
        assertTrue(LessonText.isAlike(one, "Bleeding the front brakes"))
        assertFalse(LessonText.isAlike(one, "How do I change the engine oil?"))
    }

    @Test fun `citations are read in every way models write them`() {
        assertEquals(setOf(1, 3, 4), Learning.cited("Loosen it [1]. Then lift [3, 4]. See [no]."))
    }

    // A second look at photos

    @Test fun `what an earlier model saw can be replaced`() {
        val studied = StudyText.add("Words in the photo", "An old view", "")
        assertTrue(StudyText.isStudied(studied))
        val fresh = StudyText.forget(studied)
        assertFalse(StudyText.isStudied(fresh))
        assertEquals("Words in the photo", fresh.trim())
        assertNotNull(StudyText.add(fresh, "A better view", "").also { assertFalse("old view" in it) })
    }
}
