package com.carangels.app.notes

/**
 * A chart or drawing the app makes itself from values in an answer. The app never adds a value of its own: when the
 * answer does not print one, there is no drawing.
 */
sealed interface Sketch {
    /** Torques compared in newton metres, in working order. */
    data class Torques(val rows: List<NoteRow>) : Sketch

    /** The crosswise order for the nuts or bolts of one wheel. [order] holds the position, clockwise from the top, for each turn. */
    data class WheelNuts(val order: List<Int>, val torque: String?) : Sketch

    data class TyrePressures(val front: String, val rear: String) : Sketch

    /** A gap set with a feeler gauge. */
    data class Gaps(val rows: List<NoteRow>) : Sketch

    /** Quantities of fluids in litres. */
    data class Fluids(val rows: List<NoteRow>) : Sketch
}

object Sketches {
    private const val MAX_ROWS = 8
    private const val MOST = 3
    private val SPARK = Regex("""spark|plug|points|gap|contact|electrod|bougie|rupteur|écartement|bujía|platinos|candel|puntine|zündkerz|unterbrecher|elektroden|valve|tappet|clearance|soupape|jeu|culbuteur|válvula|holgura|taqué|valvol|gioco|punteri|ventil|spiel""", RegexOption.IGNORE_CASE)
    private val MILLIMETRES = Regex("""\d+(?:[.,]\d+)?\s?(?:mm|in(?:ch(?:es)?)?|")(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val LITRES = Regex("""(\d+(?:[.,]\d+)?)\s?(?:l|lit(?:re|er|ro)s?|litri)(?!\p{L})""", RegexOption.IGNORE_CASE)
    private val FRONT = Regex("""front|avant|delanter|anterior|vorn|vorder""", RegexOption.IGNORE_CASE)
    private val REAR = Regex("""rear|back|arrière|traser|posterior|hinten|hinter""", RegexOption.IGNORE_CASE)
    private val TYRE = Regex("""tyre|tire|pneu|neumátic|gomm|reifen""", RegexOption.IGNORE_CASE)
    private const val PRESSURE = """\d+(?:[.,]\d+)?\s?(?:bar|psi|kPa|lb/in²?)"""
    private val WHEEL_NUTS = Regex("""\b([3-6]|three|four|five|six|trois|quatre|cinq|tres|cuatro|cinco|seis|quattro|cinque|sei|drei|vier|fünf|sechs)\s(?:\p{L}+\s)?(?:wheel|lug|roue|rueda|ruota|rad)[\p{L}\s]{0,3}(?:nuts?|bolts?|studs?|écrous?|vis|tuercas?|tornillos?|dadi|bulloni|muttern|schrauben|bolzen)|\b([3-6]|three|four|five|six|trois|quatre|cinq|tres|cuatro|cinco|seis|quattro|cinque|sei|drei|vier|fünf|sechs)\s(?:écrous?|vis|tuercas?|tornillos?|dadi|bulloni)\s(?:de\s(?:la\s)?|della\s)(?:roue|rueda|ruota)|\b(drei|vier|fünf|sechs|[3-6])\s(?:radmuttern|radschrauben|radbolzen)""", RegexOption.IGNORE_CASE)
    private val COUNTS = mapOf(
        "three" to 3, "trois" to 3, "tres" to 3, "drei" to 3, "four" to 4, "quatre" to 4, "cuatro" to 4, "quattro" to 4, "vier" to 4,
        "five" to 5, "cinq" to 5, "cinco" to 5, "cinque" to 5, "fünf" to 5, "six" to 6, "seis" to 6, "sei" to 6, "sechs" to 6,
    )
    private val WHEEL = Regex("""wheel|lug|roue|rueda|ruota|\brad""", RegexOption.IGNORE_CASE)

    /** The order in which each nut is followed by the one farthest from it. */
    private val ORDERS = mapOf(3 to listOf(0, 1, 2), 4 to listOf(0, 2, 1, 3), 5 to listOf(0, 2, 4, 1, 3), 6 to listOf(0, 3, 1, 4, 2, 5))

    /** @param answer an answer, or the steps and values of a note */
    fun of(answer: String): List<Sketch> {
        // A value nobody has checked must not look like one from the manual.
        val text = ValueCheck.replaceMarked(answer, "")
        val rows = rows(text)
        val torques = rows.filter { it.torque != null }.distinctBy { it.name.lowercase() }
        return listOfNotNull(
            wheelNuts(text, torques),
            tyres(text),
            torques.takeIf { it.size >= 2 }?.let { Sketch.Torques(it.take(MAX_ROWS)) },
            rows.filter { it.torque == null && MILLIMETRES.containsMatchIn(it.value) && SPARK.containsMatchIn(it.name) }.distinct().takeIf { it.isNotEmpty() }?.let { Sketch.Gaps(it.take(3)) },
            rows.filter { litres(it) != null }.distinctBy { it.name.lowercase() }.distinctBy(::litres).takeIf { it.size >= 2 }?.let { Sketch.Fluids(it.take(MAX_ROWS)) },
        ).take(MOST)
    }

    fun litres(row: NoteRow): Double? = LITRES.find(row.value)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

    /** Values with a name: the rows of tables, and lines that say what a value is for. */
    private fun rows(text: String): List<NoteRow> {
        val blocks = AnswerBlocks.of(text.replace(NoteText.CITATION, ""))
        val table = blocks.filterIsInstance<AnswerBlock.Table>().flatMap { it.rows }.mapNotNull { row ->
            val value = row.drop(1).firstOrNull { NoteText.MEASURE.containsMatchIn(it) } ?: return@mapNotNull null
            NoteRow(row.first().replace("**", ""), value.replace("**", ""))
        }
        val lines = blocks.mapNotNull {
            when (it) {
                is AnswerBlock.Item -> it.text
                is AnswerBlock.Text -> it.text
                else -> null
            }
        }.joinToString("\n").replace("**", "")
        // A step says "Tighten the caliper bolts to 70 Nm". The table names the same value better.
        val known = table.mapNotNull { it.torque }
        return (table + ManualValues(listOf(lines)).rows.filter { row -> row.torque == null || known.none { it == row.torque } }.map { it.copy(name = withoutVerb(it.name)) }).filter { it.name.isNotBlank() }
    }

    private fun withoutVerb(name: String): String {
        val words = name.split(' ')
        return if (words.size > 2 && StepAction.of(words.first()) != StepAction.OTHER) words.drop(1).dropWhile { it.lowercase() in ARTICLES }.joinToString(" ").replaceFirstChar(Char::uppercase) else name
    }

    private fun wheelNuts(text: String, torques: List<NoteRow>): Sketch? {
        val count = WHEEL_NUTS.find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.lowercase() ?: return null
        val order = ORDERS[count.toIntOrNull() ?: COUNTS[count]] ?: return null
        return Sketch.WheelNuts(order, torques.find { WHEEL.containsMatchIn(it.name) }?.value)
    }

    private fun tyres(text: String): Sketch? {
        val plain = text.replace("**", "").replace(NoteText.CITATION, "")
        if (!TYRE.containsMatchIn(plain)) return null
        fun pressure(place: Regex): String? = plain.lines().firstNotNullOfOrNull { line ->
            place.findAll(line).firstNotNullOfOrNull { found ->
                // "Front: 2.2 bar, rear: 2.5 bar" holds both. The value after the word is meant.
                Regex("""^[^\d\n]{0,40}?($PRESSURE)""", RegexOption.IGNORE_CASE).find(line.substring(found.range.last + 1))?.groupValues?.get(1)
            }
        }
        val front = pressure(FRONT) ?: return null
        return Sketch.TyrePressures(front, pressure(REAR) ?: return null)
    }

    private val ARTICLES = setOf("the", "a", "all", "both", "le", "la", "les", "l'", "el", "los", "las", "il", "i", "gli", "lo", "der", "die", "das", "den", "dem")
}
