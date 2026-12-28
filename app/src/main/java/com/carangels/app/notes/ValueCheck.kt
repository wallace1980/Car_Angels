package com.carangels.app.notes

import kotlin.math.abs

/**
 * Compares every value in an answer with the texts it is based on. A model can invent a torque however strictly it is
 * told not to, and on brakes or steering that is dangerous. So the app looks for itself and marks what it cannot find.
 */
class ValueCheck(sources: List<String>) {
    private val sources = sources.map { text -> source(WORDS.replace(text) { "${NUMBER_WORDS[it.value.lowercase()]}" }) }

    /** @param printed the number as it stands in the text, before it was converted */
    private class Quantity(val kind: String, val amount: Double, val printed: Double)

    /**
     * @param bare numbers without a unit beside them, as in the columns of a table
     * @param headings kinds of units that stand alone, as in the heading of such a table
     */
    private class Source(val printed: List<Quantity>, val bare: Set<Double>, val headings: Set<String>)

    /**
     * @param finished false while the answer grows. A value at its end is not complete yet.
     * @return the answer with [MARK] behind every value that no source contains
     */
    fun mark(answer: String, finished: Boolean = true): String {
        val plain = plain(answer.replace(MARK, ""))
        return NoteText.MEASURE.replace(plain) { match ->
            val open = !finished && match.range.last >= plain.length - 2
            if (open || quantities(match.value).all(::isKnown)) match.value else match.value.trimEnd() + MARK
        }
    }

    private fun isKnown(quantity: Quantity): Boolean = sources.any { source ->
        // Books round when they give a value in two units, so a little difference is allowed.
        source.printed.any { it.kind == quantity.kind && abs(it.amount - quantity.amount) <= quantity.amount * TOLERANCE } ||
            quantity.kind in source.headings && source.bare.any { abs(it - quantity.printed) < 0.001 }
    }

    companion object {
        /** Stands behind a value that is in none of the sources. */
        const val MARK = " ⚠"
        private const val TOLERANCE = 0.02
        private val MARKED = Regex(NoteText.MEASURE.pattern + Regex.escape(MARK), RegexOption.IGNORE_CASE)
        private val NUMBER = Regex("""\d+(?:[.,]\d+)?|\.\d+""")

        /** Old English manuals write round numbers as words: "after thirty miles". */
        private val NUMBER_WORDS = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
            "twelve" to 12, "fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60, "eighty" to 80,
        )
        private val WORDS = Regex("""(?<![\p{L}-])(?:${NUMBER_WORDS.keys.joinToString("|")})(?![\p{L}-])""", RegexOption.IGNORE_CASE)

        private val FORMULA = Regex("""\$?(?<![\d.,])(\d[\d.,\s–-]*)\\(?:text|mathrm|,)\s*\{?\s*([^{}$\\]{1,12}?)\s*\}?\s*\$""")

        /** Some models write "20 Nm" as a formula, which nobody can read here and which would hide the value from the check. */
        private fun plain(answer: String): String = if ('\\' !in answer) answer else FORMULA.replace(answer) { "${it.groupValues[1].trim()} ${it.groupValues[2].trim()}" }.replace("\\_", "_")

        /** The text with something else in place of every marked value. */
        fun replaceMarked(text: String, by: String): String = text.replace(MARKED, by)

        private val HEADINGS = mapOf(
            "torque" to Regex("""N[·.]?m|(?:ft|lbf?s?)[\s·.*-]?(?:lbf?s?|ft)|kgf?[·.\s]?m|mkg""", RegexOption.IGNORE_CASE),
            "length" to Regex("""mm|inch(?:es)?""", RegexOption.IGNORE_CASE),
            "pressure" to Regex("""bar|psi|kPa""", RegexOption.IGNORE_CASE),
            "volume" to Regex("""lit(?:re|er|ro)s?|litri""", RegexOption.IGNORE_CASE),
        ).mapValues { (_, unit) -> Regex("(?<![\\p{L}\\d])(?:${unit.pattern})(?![\\p{L}\\d])", RegexOption.IGNORE_CASE) }

        private fun source(text: String): Source {
            val rest = NoteText.MEASURE.replace(text, " ")
            return Source(
                NoteText.MEASURE.findAll(text).flatMap { quantities(it.value) }.toList(),
                NUMBER.findAll(rest).mapNotNull { it.value.replace(',', '.').toDoubleOrNull() }.toSet(),
                HEADINGS.filterValues { it.containsMatchIn(rest) }.keys,
            )
        }

        /** In one unit for each kind, so "50 lb ft" and "68 Nm" are the same. A range has two. */
        private fun quantities(measure: String): List<Quantity> {
            val numbers = NUMBER.findAll(measure).toList()
            val unit = measure.substring(numbers.last().range.last + 1).trim().lowercase()
            return numbers.mapNotNull { number ->
                val amount = number.value.replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
                NoteRow("", "${number.value} $unit").torque?.let { return@mapNotNull Quantity("torque", it, amount) }
                val (kind, factor) = when {
                    unit == "mm" -> "length" to 1.0
                    unit == "cm" -> "length" to 10.0
                    unit == "in" || unit.startsWith("inch") -> "length" to 25.4
                    unit == "bar" -> "pressure" to 1.0
                    unit == "psi" -> "pressure" to 0.0689476
                    unit == "kpa" -> "pressure" to 0.01
                    unit == "ml" -> "volume" to 0.001
                    unit == "cl" -> "volume" to 0.01
                    unit.startsWith("l") -> "volume" to 1.0
                    unit == "rpm" || unit.endsWith("/min") -> "speed" to 1.0
                    unit == "km" -> "distance" to 1.0
                    unit.startsWith("mile") -> "distance" to 1.609344
                    unit == "g" -> "weight" to 0.001
                    unit == "kg" -> "weight" to 1.0
                    unit.startsWith("°") -> "degrees" to 1.0
                    else -> unit.take(1) to 1.0
                }
                Quantity(kind, amount * factor, amount)
            }
        }
    }
}
