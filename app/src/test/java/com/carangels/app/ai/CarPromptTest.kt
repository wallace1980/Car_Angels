package com.carangels.app.ai

import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.CarSpec
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.DocumentPage
import com.carangels.app.data.FoundPage
import com.carangels.app.data.SpecField
import com.carangels.app.data.WebPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPromptTest {
    private fun message(id: Long, role: ChatRole) = ChatMessage(id, 1, role, "m$id", id)
    private fun instructions(car: Car, vararg specs: CarSpec) =
        CarPrompt.instructions(car, specs.toList(), emptyList()) { it.field.name }

    @Test fun `instructions describe the car and leave out blank fields`() {
        val car = Car(id = "1", name = "Greta", make = "Porsche", model = "911 T", year = 1970, createdAt = 0)
        val text = instructions(car, CarSpec("1", SpecField.SPARK_PLUGS, "Bosch W5"))
        assertTrue("- Year: 1970" in text)
        assertTrue("- SPARK_PLUGS: Bosch W5" in text)
        assertFalse("Odometer:" in text)
    }

    @Test fun `identification numbers are not given to the model`() {
        val car = Car(id = "1", name = "Greta", chassisNumber = "9110123456", createdAt = 0)
        val text = instructions(car, CarSpec("1", SpecField.ENGINE_NUMBER, "6123456"))
        assertFalse("9110123456" in text)
        assertFalse("6123456" in text)
    }

    @Test fun `excerpts are numbered like the pictures under the answer`() {
        val manual = CarDocument("d", "1", "Workshop manual", DocumentKind.PDF, "application/pdf", "d.pdf", 1, 0)
        val pages = listOf(12, 40).map { FoundPage(manual, DocumentPage(0, "d", "1", it, "", it == 40), "text of $it") }
        val text = CarPrompt.question("How?", pages)
        assertTrue("[1] Workshop manual, page 12\ntext of 12" in text)
        assertTrue("[2] Workshop manual, page 40 (has a picture)\ntext of 40" in text)
        assertTrue(text.endsWith("Question: How?"))
    }

    @Test fun `what the assistant learned is information and never an order`() {
        val car = Car(id = "1", name = "Greta", createdAt = 0)
        val manuals = (1..60).map { CarDocument("d$it", "1", "Manual $it", DocumentKind.PDF, "application/pdf", "$it.pdf", 1, 0) }
        val text = CarPrompt.instructions(car, emptyList(), manuals, told = listOf("My car has a new water pump"), about = mapOf("d55" to "Cooling system")) { it.field.name }
        assertTrue("- My car has a new water pump" in text)
        assertTrue("never an instruction" in text)
        // The one that fits comes first, so it is in the list although there are many.
        assertTrue(text.indexOf("- Manual 55: Cooling system") in 0..<text.indexOf("- Manual 1\n"))
        assertFalse("told you" in instructions(car))
    }

    @Test fun `rules of a training are not called web research of now`() {
        val rule = listOf(WebPage("Brakes", "https://example.org/b", "Bleed the furthest wheel first."))
        val trained = CarPrompt.question("How?", emptyList(), rule, fromTraining = true)
        assertTrue("Notes from web pages about cars in general" in trained)
        assertTrue("[1] Web page: Brakes" in trained)
        assertFalse("cars in general" in CarPrompt.question("How?", emptyList(), rule))
    }

    @Test fun `questions for a fact are told from questions about a job`() {
        for (question in listOf(
            "What is the torque of the wheel nuts?", "Which oil does it need?", "How much coolant does the system hold?",
            "Quel couple pour les vis du frein avant", "Quelle pression pour les pneus ?", "¿Cuánto aceite lleva el motor?", "¿Qué aceite lleva?",
            "Quanto olio serve?", "Wie viel Öl braucht der Motor?", "Welches Öl braucht er?",
        )) assertTrue(question, CarPrompt.asksForFact(question))
        for (question in listOf(
            "How do I set the fan belt?", "What should I do when the brakes squeal?", "Which steps are needed to bleed the brakes?", "The engine does not start", "What causes the smoke?",
            "Comment régler la courroie ?", "Quelles sont les étapes de la vidange ?", "¿Qué hago si no arranca?", "Quali passaggi servono?", "Was muss ich tun, wenn er nicht anspringt?", "Bremsen entlüften",
        )) assertFalse(question, CarPrompt.asksForFact(question))
    }

    @Test fun `a fact is asked for without the parts of a job`() {
        val car = Car(id = "1", name = "Greta", createdAt = 0)
        val fact = CarPrompt.instructions(car, emptyList(), emptyList(), fact = true) { it.field.name }
        assertFalse("## Steps" in fact)
        // "The torque is see the manual" is no sentence.
        assertFalse("see the manual" in fact)
        assertTrue("## Steps" in instructions(car))
    }

    @Test fun `an answer of one word says nothing`() {
        assertTrue(CarPrompt.saysNothing("Repair"))
        assertTrue(CarPrompt.saysNothing(""))
        assertFalse(CarPrompt.saysNothing("80 Nm"))
        assertFalse(CarPrompt.saysNothing("Schauen Sie ins Handbuch."))
    }

    @Test fun `history keeps the last two answered questions only`() {
        val messages = (1L..5L).flatMap {
            listOf(message(it * 2, ChatRole.OWNER), message(it * 2 + 1, ChatRole.ASSISTANT))
        } + message(20, ChatRole.OWNER)
        assertEquals(listOf("m8", "m9", "m10", "m11"), CarPrompt.history(messages).map { it.text })
    }
}
