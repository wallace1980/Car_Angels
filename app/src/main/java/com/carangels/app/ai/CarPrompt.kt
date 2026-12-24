package com.carangels.app.ai

import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole

/** Builds what the model is told about one car. It only ever receives that car's own data. */
object CarPrompt {
    private const val MAX_TITLES = 30
    private const val MAX_HISTORY = 6

    fun instructions(car: Car, documents: List<CarDocument>): String = buildString {
        appendLine("You are a workshop assistant helping an owner maintain and repair one collector car themselves.")
        appendLine("Give practical steps in order, with the tools needed and the safety precautions.")
        appendLine("Never invent a torque, clearance, fluid type or part number. If you are not certain, say so and name the manual section to check.")
        appendLine("Prefer reversible work that preserves originality.")
        appendLine("Tell the owner to use a professional when the work on brakes, steering, fuel, airbags or lifting is beyond home equipment.")
        appendLine("Answer in the language of the question.")
        appendLine()
        appendLine("The car:")
        line("Name", car.name)
        line("Make", car.make)
        line("Model", car.model)
        line("Year", car.year?.toString().orEmpty())
        line("Engine", car.engine)
        line("Mileage", car.mileage)
        line("Owner's notes", car.description)
        if (documents.isNotEmpty()) {
            appendLine()
            appendLine("The owner has these documents. You see only the titles, not the contents. Suggest one when it is likely to help, and never claim to have read it:")
            documents.take(MAX_TITLES).forEach { appendLine("- ${it.title}") }
        }
    }.trim()

    /** The latest complete question-and-answer pairs, kept short to fit a phone model's memory. */
    fun history(messages: List<ChatMessage>): List<ChatMessage> =
        messages.zipWithNext()
            .filter { (first, second) -> first.role == ChatRole.OWNER && second.role == ChatRole.ASSISTANT }
            .takeLast(MAX_HISTORY / 2)
            .flatMap { it.toList() }

    private fun StringBuilder.line(label: String, value: String) {
        if (value.isNotBlank()) appendLine("- $label: $value")
    }
}
