package com.carangels.app.notes

import com.carangels.app.AppLanguage
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole

/** The parts of a note, in the order the model writes them. [names] are the words it may use for the heading. */
enum class NotePart(val names: String) {
    SUMMARY("GOAL|SUMMARY|OBJECTIF|BUT|RÉSUMÉ|RESUME|SYNTHÈSE|OBJETIVO|RESUMEN|OBIETTIVO|RIASSUNTO|SOMMARIO|ZIEL|ZUSAMMENFASSUNG"),
    STEPS("STEPS|ÉTAPES|ETAPES|PASOS|PASSI|PASSAGGI|FASI|SCHRITTE|ARBEITSSCHRITTE"),
    PARTS("PARTS|PIÈCES|PIECES|PIEZAS|RECAMBIOS|RICAMBI|PEZZI|PARTI|TEILE|ERSATZTEILE"),
    TOOLS("TOOLS|OUTILS|HERRAMIENTAS|ATTREZZI|UTENSILI|WERKZEUGE|WERKZEUG"),
    VALUES("VALUES|SETTINGS|TORQUES|VALEURS|RÉGLAGES|COUPLES|VALORES|AJUSTES|VALORI|REGOLAZIONI|WERTE|EINSTELLWERTE"),
    SAFETY("SAFETY|SÉCURITÉ|SECURITE|SEGURIDAD|SICUREZZA|SICHERHEIT"),
}

/** One thing to do. [details] are the other sentences about it, and [own] what the manual of this car says. */
data class NoteStep(val text: String, val details: List<String>, val own: String? = null) {
    val action get() = StepAction.of(text)
}

/** A row of a table: a part and its size, or a setting and its value. [value] and the small print in [remark] can be empty. */
data class NoteRow(val name: String, val value: String, val remark: String = "") {
    /** In newton metres, so that values in other units can be compared. Null when this is not a torque. */
    val torque: Double?
        get() = TORQUE.find(value)?.let { match ->
            val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val unit = match.groupValues[2].lowercase()
            when {
                unit.startsWith("n") -> amount
                unit.startsWith("kg") || unit.startsWith("m") -> amount * 9.80665
                unit.startsWith("in") -> amount * 0.112985
                else -> amount * 1.355818
            }
        }

    private companion object {
        val TORQUE = Regex("""(\d+(?:[.,]\d+)?)\s?(N[\s·.*-]?m|(?:ft|in)[\s·.*-]?lbf?s?|lbf?s?[\s·.*-]?(?:ft|in)|kgf?[\s·.*-]?m|mkg)(?!\p{L})""", RegexOption.IGNORE_CASE)
    }
}

/**
 * What the assistant wrote for a note.
 *
 * @param title the maintenance, inspection or service. Empty when the answer had none.
 */
data class NoteText(val title: String, val parts: Map<NotePart, List<String>>) {
    /** One or two sentences. */
    val goal: String get() = parts[NotePart.SUMMARY].orEmpty().flatMap(::sentences).take(2).joinToString(" ")

    /** Every step starts with a single instruction. */
    val steps: List<NoteStep>
        get() = parts[NotePart.STEPS].orEmpty().map { line -> sentences(line).let { NoteStep(it.first(), it.drop(1)) } }

    /** Without the parts that a small model lists a second time as tools. */
    val tools: List<String>
        get() {
            val known = rows(NotePart.PARTS).map { it.name.lowercase() }.filter { it.length >= 4 }
            return parts[NotePart.TOOLS].orEmpty().map { it.trimEnd('.') }.distinct().filterNot { tool ->
                // "New copper washer" and "Oil filter (EX-123)" are parts, "Wrench for the drain plug" is a tool.
                val words = tool.lowercase().substringBefore(" (").split(' ')
                known.any { part -> tool.lowercase().contains(part) && words.size <= part.split(' ').size + 1 }
            }
        }

    val safety: List<String> get() = parts[NotePart.SAFETY].orEmpty()

    fun rows(part: NotePart): List<NoteRow> = parts[part].orEmpty().map(::row).distinct()

    /**
     * The values, completed with torques that only stand in a step.
     *
     * @param step the name of a step, such as "Step 3"
     */
    fun values(step: (Int) -> String): List<NoteRow> {
        val listed = rows(NotePart.VALUES).filter { row -> row.value.any(Char::isDigit) }
        val known = listed.mapNotNull { it.torque }
        val fromSteps = parts[NotePart.STEPS].orEmpty().flatMapIndexed { index, line ->
            MEASURE.findAll(line).map { NoteRow(step(index + 1), it.value.trim()) }.filter { row -> row.torque?.let { it !in known } == true }
        }
        return listed + fromSteps.distinctBy { it.name to it.torque }
    }

    /** The note is about one car, whose name is printed below the title. A model often repeats it. */
    fun withoutCar(car: List<String>): NoteText {
        val start = car.filter { it.length >= 2 }.mapNotNull { name -> Regex("(?<!\\p{L})${Regex.escape(name)}(?!\\p{L})", RegexOption.IGNORE_CASE).find(title)?.range?.first }.minOrNull()
            ?: return this
        var shorter = title.take(start).trimEnd(' ', ',', '-', '–', ':', '(')
        while (true) shorter = shorter.replace(LINKING_WORD, "").takeIf { it != shorter } ?: break
        return if (shorter.count(Char::isLetter) >= 8) copy(title = shorter) else this
    }

    companion object {
        private val LINKING_WORD = Regex(
            """(?:\s(?:for|of|on|the|your|a|de|du|des|la|le|les|votre|pour|sur|del|el|su|para|en|della|dell|per|il|von|vom|für|am|an|der|die|das|den|dem|ihr|ihrem|ihres|19\d\d)|\s[dl]['’])$""",
            RegexOption.IGNORE_CASE,
        )

        /** Together with the answer, this fits the model's memory. */
        private const val MAX_CONVERSATION = 6_000
        private const val MAX_QUESTION = 400

        /** A message is left out rather than cut to less than this. */
        private const val MIN_MESSAGE = 200
        private const val MAX_TITLE = 80

        fun instructions(language: AppLanguage) =
            "You turn a conversation about a car repair into a job card for the workshop. Use only what the conversation says. " +
                "Copy every number and unit exactly. Never add a value. Keep every detail that is needed to do the work. Write in ${language.englishName}."

        /** @param knownTitles names already used in the app for this car's services and inspection */
        fun question(car: String, conversation: String, knownTitles: List<String>, language: AppLanguage): String = buildString {
            appendLine("Conversation about a ${car.ifEmpty { "car" }}:")
            appendLine()
            appendLine(conversation)
            appendLine()
            // The steps come before the parts: small models otherwise go on listing parts and put the steps among them.
            appendLine("Write the job card in ${language.englishName} in exactly this form. Keep the words in capitals as they are:")
            appendLine("TITLE: the name of the maintenance, inspection or service, 3 to 8 words, without the name of the car")
            appendLine("GOAL: one short sentence")
            appendLine("STEPS:")
            appendLine("1. one action, starting with a verb, with its value if the conversation gives one. Then one or two sentences that say how to do it")
            appendLine("2. the next action, and so on, in working order")
            appendLine("PARTS:")
            appendLine("- part or fluid | size or quantity")
            appendLine("TOOLS:")
            appendLine("- tool")
            appendLine("VALUES:")
            appendLine("- what is tightened, set or measured | value with unit")
            appendLine("SAFETY:")
            appendLine("- one precaution, at most 15 words")
            appendLine()
            if (knownTitles.isNotEmpty()) appendLine("The owner's services are: ${knownTitles.joinToString("; ")}. If the note is about one of these, its name is the title, translated to ${language.englishName}.")
            append("Leave out a part when the conversation says nothing about it. Every line in ${language.englishName}. Stop after the last precaution.")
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
                val text = ValueCheck.replaceMarked(message.text, "(value to look up in the manual)").replace(CITATION, "").trim()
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
        private fun heading(names: String) = Regex("""^[\s#*_]*(?:$names|${names.lowercase()})(?!\p{L})[^:|]{0,30}:[\s*_]*(.*)$""", RegexOption.IGNORE_CASE)

        /** A heading written as a list line or in the singular, such as "- STEP:". Only when nothing follows it. */
        private val LOOSE_HEADINGS = mapOf(
            NotePart.PARTS to "PART|PIÈCE|PIEZA|PEZZO|TEIL",
            NotePart.STEPS to "STEP|ÉTAPE|ETAPE|PASO|PASSO|SCHRITT|ARBEITSSCHRITT",
            NotePart.TOOLS to "TOOL|OUTIL|HERRAMIENTA|ATTREZZO",
            NotePart.VALUES to "VALUE|VALEUR|VALOR|VALORE|WERT",
        ).let { singular ->
            NotePart.entries.associateWith { part ->
                val names = listOfNotNull(part.names, singular[part]).joinToString("|")
                Regex("""^[\s#*_•–-]*(?:$names|${names.lowercase()})[\s*_]*:[\s*_]*$""", RegexOption.IGNORE_CASE)
            }
        }

        /** Words of the form that a model copies in front of its own text. */
        private val COPIED = Regex("^(?:PART|FLUID|TOOL|VALUE|STEP|PRECAUTION)S?:\\s*")
        private val LIST_MARK = Regex("""^\s*(?:[-*•–]|\d{1,2}[.)])\s+""")
        private val NUMBER_MARK = Regex("""^\s*\d{1,2}[.)]\s+""")
        private val NOTHING = Regex("""^\W*(none|n/a|not (?:given|mentioned|specified)|aucune?|ninguna?|nessuna?|keine?)\W*$""", RegexOption.IGNORE_CASE)

        /** Reads the form back. Small models change details of it, so bold marks, translated headings and extra lines are accepted. */
        fun parse(answer: String): NoteText {
            var title = ""
            val parts = linkedMapOf<NotePart, MutableList<String>>()
            // Text before the first heading belongs to the goal, and a numbered list to the steps, so nothing is lost when
            // a model ignores the form.
            var part = NotePart.SUMMARY
            var headed = false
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
                    headed = true
                    continue
                }
                val heading = HEADINGS.firstNotNullOfOrNull { (part, pattern) -> pattern.find(line)?.let { part to it.groupValues[1] } }
                if (heading != null) {
                    part = heading.first
                    headed = true
                } else if (!headed && NUMBER_MARK.containsMatchIn(line)) {
                    part = NotePart.STEPS
                }
                val text = plain(heading?.second ?: line)
                if (text.any(Char::isLetterOrDigit) && !NOTHING.matches(text)) parts.getOrPut(part) { mutableListOf() } += text
            }
            return NoteText(title, parts)
        }

        private fun plain(line: String) =
            line.replace(LIST_MARK, "").replace("**", "").replace("__", "").replace(Regex("^#+\\s*"), "").replace(CITATION, "").trim().replace(COPIED, "").replaceFirstChar(Char::uppercase)

        private fun cleanTitle(text: String): String =
            plain(text).trim('"', '\'', '«', '»', '“', '”', '„', '.', ' ', '*').take(MAX_TITLE).takeIf { it.count(Char::isLetter) >= 4 }.orEmpty()

        /** After ".", "!" or "?" when a new sentence follows, but not after a short word such as "Nr." or "inkl.". A short unit such as "mm." can end one. */
        private val SENTENCE_END = Regex("""(?:(?<=[\p{L}\d)%°]{4}[.;])|(?<=\s\p{Ll}{3}[.;])(?<!\s(?:max|min|abb|bzw|ggf|usw|etc|env|vol|pos|art|fig|dia|ref|réf|nos|acc|gem|inc)\.)|(?<=][.;])|(?<=\d-?W-?\d\d[.;])|(?<=\d\s?\p{L}{1,3}[.;])|(?<=[!?]))(?<!inkl\.|evtl\.)\s+(?=[¿¡]?\p{Lu})""")

        fun sentences(line: String): List<String> = line.split(SENTENCE_END).map(String::trim).filter(String::isNotEmpty).ifEmpty { listOf(line) }

        private val SEPARATORS = listOf(Regex("""\s*\|\s*"""), Regex(""":\s+"""), Regex("""\s+[–—-]\s+"""))
        private val IN_BRACKETS = Regex("""^(.*\S)\s*\(([^()]*\d[^()]*)\)\.?$""")

        /** Splits "Wheel nuts | 80 Nm". Small models also write a colon, a dash or brackets. */
        fun row(line: String): NoteRow {
            for (separator in SEPARATORS) {
                val cells = line.split(separator, limit = 2)
                if (cells.size < 2 || cells[0].isBlank()) continue
                val value = cells[1].replace('|', ',').trim().trimEnd('.', ',')
                return NoteRow(cells[0].trim(), if (NOTHING.matches(value) || value.none(Char::isLetterOrDigit)) "" else value)
            }
            IN_BRACKETS.find(line)?.let { return NoteRow(it.groupValues[1], it.groupValues[2]) }
            return NoteRow(line.trim().trimEnd('.'), "")
        }

        /** A number with its unit, printed in bold because the owner looks for it while working. */
        val MEASURE = Regex(
            // Old manuals give gaps as "0.025 in." or ".025 in.". Without the zeros "in" is just a word.
            """(?<![\p{L}\d.,])0?\.\d{2,4}(?:\s?(?:-|–|to)\s?0?\.\d{2,4})?\s?in\b|(?<![\p{L}\d.,])\d+(?:[.,]\d+)?(?:\s?(?:-|–|to|à|a|bis)\s?\d+(?:[.,]\d+)?)?\s?""" +
                """(?:N[\s·.*-]?m|(?:ft|in)[\s·.*-]?lbf?s?|lbf?s?[\s·.*-]?(?:ft|in)|kgf?[\s·.*-]?m|mm|cm|inch(?:es)?|bar|psi|kPa|°\s?[CF]?|""" +
                """lit(?:re|er|ro)s?|litri|ml|cl|l|rpm|tr/min|U/min|km|miles?|kg|g|V|A|Ω|ohms?)(?![\p{L}\d])""",
            RegexOption.IGNORE_CASE,
        )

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
