package com.carangels.app.ai

import com.carangels.app.data.Car
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPromptTest {
    private fun message(id: Long, role: ChatRole) = ChatMessage(id, "car", role, "m$id", id)

    @Test fun `instructions describe the car and leave out blank fields`() {
        val car = Car(id = "1", name = "Greta", make = "Porsche", model = "911 T", year = 1970, createdAt = 0)
        val text = CarPrompt.instructions(car, emptyList())
        assertTrue("- Year: 1970" in text)
        assertFalse("Mileage:" in text)
        assertFalse("documents" in text)
    }

    @Test fun `the chassis number is not given to the model`() {
        val car = Car(id = "1", name = "Greta", chassisNumber = "9110123456", createdAt = 0)
        assertFalse("9110123456" in CarPrompt.instructions(car, emptyList()))
    }

    @Test fun `history keeps the last three answered questions only`() {
        val messages = (1L..5L).flatMap {
            listOf(message(it * 2, ChatRole.OWNER), message(it * 2 + 1, ChatRole.ASSISTANT))
        } + message(20, ChatRole.OWNER)
        assertEquals(listOf("m6", "m7", "m8", "m9", "m10", "m11"), CarPrompt.history(messages).map { it.text })
    }
}
