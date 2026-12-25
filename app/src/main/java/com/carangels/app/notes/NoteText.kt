package com.carangels.app.notes

import androidx.annotation.StringRes
import com.carangels.app.AppLanguage
import com.carangels.app.R
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole

/** The parts of a note, in the order they are printed. [names] are the words a model may use for the heading. */
enum class NotePart(@StringRes val heading: Int, val names: String) {
    SUMMARY(R.string.note_summary, "SUMMARY|RÉSUMÉ|RESUME|SYNTHÈSE|RESUMEN|RIASSUNTO|SOMMARIO|ZUSAMMENFASSUNG"),
    PARTS(R.string.note_parts, "PARTS|PIÈCES|PIECES|PIEZAS|RECAMBIOS|RICAMBI|PEZZI|PARTI|TEILE|ERSATZTEILE"),
    STEPS(R.string.note_steps, "STEPS|ÉTAPES|ETAPES|PASOS|PASSI|PASSAGGI|FASI|SCHRITTE|ARBEITSSCHRITTE"),
    SAFETY(R.string.note_safety, "SAFETY|SÉCURITÉ|SECURITE|SEGURIDAD|SICUREZZA|SICHERHEIT"),
}

/**
 * What the assistant wrote for a note.
 *
 * @param title the maintenance, inspection or service. Empty when the answer had none.
 */
data class NoteText(val title: String, val parts: Map<NotePart, List<String>>) {
    companion object {
        /** Together with the answer, this fits the model's memory. */
        private const val MAX_CONVERSATION = 6_000
        private const val MAX_QUESTION = 400

        /** A message is left out rather than cut to less than this. */
        private const val MIN_MESSAGE = 200
        private const val MAX_TITLE = 80

        fun instructions(language: AppLanguage) =
            "You turn a conversation about a car repair into a short note for the workshop. Use only what the conversation says. " +
                "Copy every number and unit exactly. Never add a value. Write in ${language.englishName}."

        /** @param knownTitles names already used in the app for this car's services and inspection */
        fun question(car: String, conversation: String, knownTitles: List<String>, language: AppLanguage): String = buildString {
            appendLine("Conversation about a ${car.ifEmpty { "car" }}:")
            appendLine()
            appendLine(conversation)
            appendLine()
            // The steps come before the parts: small models otherwise go on listing parts and put the steps among them.
            appendLine("Write the note in ${language.englishName}, at most 350 words, in exactly this form. Keep the five words in capitals as they are:")
            appendLine("TITLE: the name of the maintenance, inspection or service, 3 to 8 words, without the name of the car")
            appendLine("SUMMARY:")
            appendLine("the problem and the solution, 2 to 4 sentences")
            appendLine("STEPS:")
            appendLine("1. the first thing to do")
            appendLine("2. the next thing to do, and so on")
            appendLine("PARTS:")
            appendLine("- each part, fluid and tool, with its size, quantity or torque")
            appendLine("SAFETY:")
            appendLine("- each precaution")
            appendLine()
            if (knownTitles.isNotEmpty()) appendLine("The owner's services are: ${knownTitles.joinToString("; ")}. If the note is about one of these, its name is the title, translated to ${language.englishName}.")
            append("Write only these five parts, every line in ${language.englishName}. Stop after the last precaution.")
        }

        /**
         * The conversation as plain text. When it is too long the oldest messages are left out.
         *
         * @return the text, and whether it is complete
         */
        fun conversation(messages: List<ChatMessage>): Pair<String, Boolean> {
            val kept = ArrayDeque<String>()
            var length = 0
            var complete = true
            for (message in messages.asReversed()) {
                val room = MAX_CONVERSATION - length
                if (room < MIN_MESSAGE) {
                    complete = false
                    break
                }
                val limit = if (message.role == ChatRole.OWNER) minOf(MAX_QUESTION, room) else room
                // Citations such as [2] start again in every answer, so they mean nothing in a summary.
                val text = message.text.replace(CITATION, "").trim()
                if (text.length > limit) complete = false
                val line = (if (message.role == ChatRole.OWNER) "Owner: " else "Assistant: ") + text.take(limit)
                kept.addFirst(line)
                length += line.length
            }
            return kept.joinToString("\n\n") to complete
        }

        val CITATION = Regex("""\s?\[\d+(?:\s?,\s?\d+)*]""")
        private val TITLE = heading("TITLE|TITRE|TÍTULO|TITULO|TITOLO|TITEL")
        private val HEADINGS = NotePart.entries.map { it to heading(it.names) }

        // Both cases are written out, because ignoring the case of É depends on the Java version.
        private fun heading(names: String) = Regex("""^[\s#*_]*(?:$names|${names.lowercase()})(?!\p{L})[^:]{0,30}:[\s*_]*(.*)$""", RegexOption.IGNORE_CASE)

        /** A heading written as a list line or in the singular, such as "- STEP:". Only when nothing follows it. */
        private val LOOSE_HEADINGS = mapOf(
            NotePart.PARTS to "PART|PIÈCE|PIEZA|PEZZO|TEIL",
            NotePart.STEPS to "STEP|ÉTAPE|ETAPE|PASO|PASSO|SCHRITT|ARBEITSSCHRITT",
        ).let { singular ->
            NotePart.entries.associateWith { part ->
                val names = listOfNotNull(part.names, singular[part]).joinToString("|")
                Regex("""^[\s#*_•–-]*(?:$names|${names.lowercase()})[\s*_]*:[\s*_]*$""", RegexOption.IGNORE_CASE)
            }
        }

        /** Words of the form that a model copies in front of its own text. */
        private val COPIED = Regex("^(?:PART|FLUID|TOOL|VALUE|STEP|PRECAUTION)S?:\\s*")
        private val LIST_MARK = Regex("""^\s*(?:[-*•–]|\d{1,2}[.)])\s+""")
        private val NOTHING = Regex("""^\W*(none|n/a|aucune?|ninguna?|nessuna?|keine?)\W*$""", RegexOption.IGNORE_CASE)

        /** Reads the form back. Small models change details of it, so bold marks, translated headings and extra lines are accepted. */
        fun parse(answer: String): NoteText {
            var title = ""
            val parts = linkedMapOf<NotePart, MutableList<String>>()
            // Text before the first heading belongs to the summary, so nothing is lost when a model ignores the form.
            var part = NotePart.SUMMARY
            var afterBlank = false
            for (line in answer.lines()) {
                // The form ends with the precautions. Models sometimes add a comment or repeat the conversation after them.
                val ended = afterBlank && part == NotePart.SAFETY && NotePart.SAFETY in parts && !LIST_MARK.containsMatchIn(line)
                if (line.isBlank()) {
                    afterBlank = true
                    continue
                }
                if (ended) break
                afterBlank = false
                val named = TITLE.find(line)
                if (named != null) {
                    if (title.isEmpty()) title = cleanTitle(named.groupValues[1])
                    continue
                }
                val loose = LOOSE_HEADINGS.entries.find { it.value.matches(line) }?.key
                if (loose != null) {
                    part = loose
                    continue
                }
                val heading = HEADINGS.firstNotNullOfOrNull { (part, pattern) -> pattern.find(line)?.let { part to it.groupValues[1] } }
                if (heading != null) part = heading.first
                val text = plain(heading?.second ?: line)
                if (text.isNotEmpty() && !NOTHING.matches(text)) parts.getOrPut(part) { mutableListOf() } += text
            }
            return NoteText(title, parts)
        }

        private fun plain(line: String) =
            line.replace(LIST_MARK, "").replace("**", "").replace("__", "").replace(Regex("^#+\\s*"), "").replace(CITATION, "").trim().replace(COPIED, "").replaceFirstChar(Char::uppercase)

        private fun cleanTitle(text: String): String =
            plain(text).trim('"', '\'', '«', '»', '“', '”', '„', '.', ' ', '*').take(MAX_TITLE).takeIf { it.count(Char::isLetter) >= 4 }.orEmpty()

        /**
         * Figures in the note that the conversation does not contain. The model may have changed or invented them, so the
         * note names them for the owner to check.
         */
        fun unsupportedFigures(note: NoteText, source: String): List<String> {
            val known = NUMBER.findAll(source).map { value(it.value) }.toSet()
            return note.parts.values.flatten().plus(note.title).flatMap { NUMBER.findAll(it).map(MatchResult::value) }
                // Small whole numbers are mostly counts, such as "2 bolts".
                .filter { figure -> value(figure).let { it !in known && (it.length > 1 || figure.length > 1) } }
                .distinct()
        }

        private val NUMBER = Regex("""\d{1,3}(?:[ .,'’\u00a0\u202f]\d{3})+(?![\d.,]*\d)|\d+(?:[.,]\d+)?""")

        /** The same text for "3,000", "3.000" and "3 000", and for "0.30" and "0,3". */
        private fun value(figure: String): String {
            if (Regex("""\d{1,3}(?:[ .,'’\u00a0\u202f]\d{3})+""").matches(figure) && !figure.startsWith("0")) return figure.filter(Char::isDigit)
            val decimal = figure.replace(',', '.')
            return if ('.' in decimal) decimal.trimEnd('0').trimEnd('.') else decimal.trimStart('0').ifEmpty { "0" }
        }
    }
}
