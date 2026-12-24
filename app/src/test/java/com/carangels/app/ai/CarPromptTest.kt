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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPromptTest {
    private fun message(id: Long, role: ChatRole) = ChatMessage(id, "car", role, "m$id", id)
    private fun instructions(car: Car, vararg specs: CarSpec) =
        CarPrompt.instructions(car, specs.toList(), emptyList()) { it.field.name }

    @Test fun `instructions describe the car and leave out blank fields`() {
        val car = Car(id = "1", name = "Greta", make = "Porsche", model = "911 T", year = 1970, createdAt = 0)
        val text = instructions(car, CarSpec("1", SpecField.SPARK_PLUGS, "Bosch W5"))
        assertTrue("- Year: 1970" in text)
        assertTrue("- SPARK_PLUGS: Bosch W5" in text)
        assertFalse("Mileage:" in text)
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

    @Test fun `history keeps the last two answered questions only`() {
        val messages = (1L..5L).flatMap {
            listOf(message(it * 2, ChatRole.OWNER), message(it * 2 + 1, ChatRole.ASSISTANT))
        } + message(20, ChatRole.OWNER)
        assertEquals(listOf("m8", "m9", "m10", "m11"), CarPrompt.history(messages).map { it.text })
    }
}
