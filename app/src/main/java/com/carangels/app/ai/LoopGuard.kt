package com.carangels.app.ai

/**
 * Notices when a model repeats itself. Small models sometimes get caught in a circle, most often with short questions,
 * and would then write until their memory is full.
 */
class LoopGuard(private val longest: Int = LONGEST_ANSWER) {
    private var checked = 0

    /**
     * @param text the whole answer so far. It only grows.
     * @return null while all is well, or the part worth keeping when the answer has to stop
     */
    fun check(text: String): String? {
        if (text.length < checked + STEP) return null
        checked = text.length
        val end = circle(text) ?: repeatedLines(text) ?: if (text.length > longest) longest else return null
        return wholeSentences(text.take(end))
    }

    /** The same characters again and again at the end. Returns the length up to the end of their first round. */
    private fun circle(text: String): Int? {
        for (period in 1..minOf(LONGEST_ROUND, text.length / 3)) {
            var same = 0
            while (same + period < text.length && text[text.length - 1 - same] == text[text.length - 1 - same - period]) same++
            val round = text.substring(text.length - period)
            // Lines of dashes and dots are part of tables.
            if (round.none(Char::isLetterOrDigit)) {
                if (same > MAX_RULE) return text.length - same
                continue
            }
            if (same >= maxOf(period * 2, SHORTEST_CIRCLE)) return text.length - same
        }
        return null
    }

    /** A line that comes back, whatever its number. Returns the length before the first return. */
    private fun repeatedLines(text: String): Int? {
        val seen = HashMap<String, Int>()
        val alike = HashMap<String, Int>()
        val second = HashMap<String, Int>()
        var at = 0
        // The last line is not complete yet.
        for (line in text.split('\n').dropLast(1)) {
            val words = line.replace(LIST_NUMBER, "").trim(' ', '*', '-', '•', '#', '|').lowercase()
            if (words.count(Char::isLetter) >= MIN_LINE) {
                val times = (seen[words] ?: 0) + 1
                seen[words] = times
                if (times == 2) second[words] = at
                if (times == 3) return second.getValue(words)
                // "Tighten bolt 1", "Tighten bolt 2": fine for one engine, not without end.
                val shape = words.replace(DIGITS, "#")
                val likewise = (alike[shape] ?: 0) + 1
                alike[shape] = likewise
                if (likewise > MAX_ALIKE) return at
            }
            at += line.length + 1
        }
        return null
    }

    private fun wholeSentences(text: String): String {
        val end = text.indexOfLast { it in ".!?\n|" }
        return (if (end >= text.length / 2) text.take(end + 1) else text).trimEnd()
    }

    companion object {
        const val LONGEST_ANSWER = 7_000
        private const val STEP = 24
        private const val LONGEST_ROUND = 400
        private const val SHORTEST_CIRCLE = 60
        private const val MAX_RULE = 240
        private const val MIN_LINE = 14
        private const val MAX_ALIKE = 16
        private val LIST_NUMBER = Regex("""^\s*(?:[-*•#|]\s*)*\d{1,3}[.)]\s*""")
        private val DIGITS = Regex("""\d+""")
    }
}
