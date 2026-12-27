package com.carangels.app.voice

import com.carangels.app.notes.ValueCheck

/**
 * Units a phone's voice reads wrongly, in the words of the owner's language. Several voices say "nanometre" for Nm.
 *
 * @param to the word between two numbers, as in "10 to 12"
 * @param unchecked said after a value that is in none of the documents
 */
data class UnitWords(val newtonMetre: String, val footPound: String, val kilogramMetre: String, val to: String, val unchecked: String)

/** Turns written answers into text for a voice. */
object SpokenText {
    private val SOURCE = Regex("""\s?\[(?:\d+(?:\s?[,;–-]\s?\d+)*|N/?A)]""", RegexOption.IGNORE_CASE)
    private val LINK = Regex("""\[([^\]]+)]\([^)]*\)""")
    private val ADDRESS = Regex("""(?:https?://|www\.)\S+?(?=[.,;:!?)]*(?:\s|$))""")
    private val TABLE_LINE = Regex("""(?m)^\s*\|?[\s:|-]*-{3,}[\s:|-]*$""")
    private val LINE_START = Regex("""(?m)^\s*(?:#{1,6}\s+|>\s+|[*•-]\s+|\[[ xX]]\s+)+""")
    private val MARKS = Regex("""\*+|`+|(?<!\w)_+|_+(?!\w)""")
    private const val NM = """N\s?[·.*⋅]\s?m|Nm|nm|N m"""
    private const val FOOT_POUND = """(?:ft|foot|feet)[\s·.-]?(?:lbf?|lbs|pounds?)|(?:lbf?|lbs|pounds?)[\s·.-]?(?:ft|foot|feet)"""
    private const val KGM = """kgf?\s?[·.⋅]?\s?m|m\s?[·.⋅]?\s?kg|mkg"""
    private const val NUMBER = """\d+(?:[.,]\d+)?"""
    private val RANGE = Regex("""($NUMBER)\s?[-–]\s?($NUMBER)(?=\s?(?:$NM|$FOOT_POUND|$KGM|mm|cm|km|m|bar|psi|°|%|V|A|l|L|litres?|liters?|rpm|kg|g)(?![\w²³]))""")
    private val NEWTON_METRE = unit(NM)
    private val FOOT_POUNDS = unit(FOOT_POUND)
    private val KILOGRAM_METRE = unit(KGM)

    private fun unit(names: String) = Regex("""(?<=\d)\s?(?:$names)(?![\w²³])""")

    fun clean(text: String, words: UnitWords): String = text
        .replace(LINK, "$1")
        .replace(ValueCheck.MARK, ", ${words.unchecked},")
        .replace(SOURCE, "")
        .replace(ADDRESS, "")
        .replace(TABLE_LINE, "")
        .replace(LINE_START, "")
        .replace(MARKS, "")
        .replace(RANGE) { "${it.groupValues[1]} ${words.to} ${it.groupValues[2]}" }
        .replace(NEWTON_METRE) { " ${words.newtonMetre}" }
        .replace(FOOT_POUNDS) { " ${words.footPound}" }
        .replace(KILOGRAM_METRE) { " ${words.kilogramMetre}" }
        // The cells of a table row become a list.
        .lines().joinToString(" ") { line -> if ('|' in line) line.split('|').map(String::trim).filter(String::isNotEmpty).joinToString(", ") else line.trim() }
        .replace(Regex("""\s+"""), " ").replace(Regex("""\s+([.,;])"""), "$1").trim()
}

/**
 * Hands out the sentences of an answer while the model is still writing it, so the voice can start before the end.
 */
class SentenceReader {
    private var read = 0

    /**
     * @param text the whole answer so far. It only grows.
     * @param finished true when nothing follows, so the last sentence counts without a full stop
     */
    fun next(text: String, finished: Boolean): List<String> {
        val sentences = mutableListOf<String>()
        // The end of an answer is cut off when the model began to repeat itself.
        read = minOf(read, text.length)
        var at = read
        while (at < text.length) {
            if (isEnd(text, at)) {
                sentences += text.substring(read, at + 1)
                read = at + 1
            }
            at++
        }
        if (finished && read < text.length) {
            sentences += text.substring(read)
            read = text.length
        }
        return sentences.filter { sentence -> sentence.any(Char::isLetterOrDigit) }
    }

    private fun isEnd(text: String, at: Int): Boolean {
        val char = text[at]
        if (char == '\n') return true
        if (char !in ".!?…") return false
        // "14.5" and a full stop that may still become one.
        if (text.getOrNull(at + 1)?.isWhitespace() != true) return false
        if (char != '.') return true
        val word = text.substring(read, at).takeLastWhile { !it.isWhitespace() }.trimStart('(', '*', '"', '«')
        // The number of a step, as in "2. Loosen the nut", and abbreviations.
        return !(word.isNotEmpty() && word.all(Char::isDigit) && text.substring(read, at).isBlankBefore(word)) &&
            word.lowercase() !in ABBREVIATIONS && !(word.length == 1 && word[0].isLetter())
    }

    private fun String.isBlankBefore(word: String) = dropLast(word.length).all { !it.isLetterOrDigit() }

    private companion object {
        val ABBREVIATIONS = setOf(
            "e.g", "i.e", "approx", "max", "min", "no", "nr", "fig", "vs", "incl", "env", "réf", "ex", "p.ej", "aprox", "núm", "pág",
            "ecc", "es", "ca", "circa", "z.b", "bzw", "d.h", "usw", "evtl", "ggf", "etc", "abb", "pos", "ref", "art",
        )
    }
}
