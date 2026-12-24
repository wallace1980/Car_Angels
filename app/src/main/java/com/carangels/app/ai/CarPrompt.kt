package com.carangels.app.ai

import com.carangels.app.data.Car
import com.carangels.app.data.CarDocument
import com.carangels.app.data.CarSpec
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import com.carangels.app.data.FoundPage

/** Builds what the model is told about one car. It only ever receives that car's own data. */
object CarPrompt {
    private const val MAX_TITLES = 20
    private const val MAX_PAIRS = 2
    private const val MAX_OLD_MESSAGE = 600

    /** @param specLabel the spec's name in the user's language */
    fun instructions(
        car: Car,
        specs: List<CarSpec>,
        documents: List<CarDocument>,
        specLabel: (CarSpec) -> String,
    ): String = buildString {
        appendLine("You are a workshop assistant helping an owner maintain and repair one collector car themselves.")
        appendLine("Each question comes with numbered excerpts from the owner's documents. Base your answer on them and cite them like [1].")
        appendLine("The owner sees every cited page as a picture under your answer. Point to the drawings and diagrams there, for example: see the drawing in [1].")
        appendLine("Take every torque, clearance, fluid, capacity and part number from the excerpts or the car details below. If they do not give it, say that it is not in the documents. Never guess one.")
        appendLine("Give short practical steps in order, with the tools needed and the safety precautions.")
        appendLine("Tell the owner to use a professional when work on brakes, steering, fuel, airbags or lifting is beyond home equipment.")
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
        specs.filterNot { it.field.identifies }.forEach { line(specLabel(it), it.value) }
        if (documents.isNotEmpty()) {
            appendLine()
            appendLine("All documents of this car:")
            documents.take(MAX_TITLES).forEach { appendLine("- ${it.title}") }
        }
    }.trim()

    /** The question with the pages found for it. Numbers match the pictures shown under the answer. */
    fun question(question: String, pages: List<FoundPage>): String = buildString {
        if (pages.isEmpty()) {
            appendLine("(No page in the owner's documents matches this question. If it is about repair or maintenance, say so first.)")
        } else {
            appendLine("Excerpts from the owner's documents:")
            pages.forEachIndexed { index, found ->
                appendLine()
                append("[${index + 1}] ${found.document.title}, page ${found.page.number}")
                appendLine(if (found.page.hasPicture) " (has a picture)" else "")
                appendLine(found.excerpt)
            }
        }
        appendLine()
        append("Question: $question")
    }

    /** The latest complete question-and-answer pairs, shortened to fit a phone model's memory. */
    fun history(messages: List<ChatMessage>): List<ChatMessage> =
        messages.zipWithNext()
            .filter { (first, second) -> first.role == ChatRole.OWNER && second.role == ChatRole.ASSISTANT }
            .takeLast(MAX_PAIRS)
            .flatMap { it.toList() }
            .map { it.copy(text = it.text.take(MAX_OLD_MESSAGE)) }

    private fun StringBuilder.line(label: String, value: String) {
        if (value.isNotBlank()) appendLine("- $label: $value")
    }
}
