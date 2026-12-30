package com.carangels.app.data

/** The model years a document or a page is for. An open end is the first or the last year there is. */
data class YearRange(val first: Int, val last: Int) {
    fun covers(year: Int) = year in first..last

    /** "2003–2005", "2003 →" */
    override fun toString() = when {
        last == LATEST -> "$first →"
        first == EARLIEST -> "→ $last"
        else -> "$first–$last"
    }

    companion object {
        private const val EARLIEST = 1886
        private const val LATEST = 2100
        private const val YEAR = """((?:19|20)\d{2})"""
        private val SPAN = Regex("""(?<![\d.])$YEAR\s?(?:[-–—_/]|to|through|à|a|al|bis)\s?$YEAR(?!\d)""", RegexOption.IGNORE_CASE)
        private val FROM = Regex("""(?<!\p{L})(?:from|since|à partir de|depuis|desde|a partir de|dal|a partire dal|ab)\s$YEAR(?!\d)|(?<!\d)$YEAR\s?(?:on|onwards?|and later|et après|en adelante|in poi)(?!\p{L})""", RegexOption.IGNORE_CASE)
        private val UNTIL = Regex("""(?<!\p{L})(?:up to|until|jusqu['’]en|jusqu['’]à|hasta|fino al|bis)\s$YEAR(?!\d)""", RegexOption.IGNORE_CASE)

        /** The years [text] names, or null. One year alone can be the date of printing and says nothing. */
        fun of(text: String): YearRange? {
            SPAN.findAll(text).forEach { match ->
                val (first, last) = match.groupValues.drop(1).map(String::toInt)
                if (first <= last) return YearRange(first, last)
            }
            FROM.find(text)?.let { match -> return YearRange(match.groupValues.drop(1).first { it.isNotEmpty() }.toInt(), LATEST) }
            return UNTIL.find(text)?.let { YearRange(EARLIEST, it.groupValues[1].toInt()) }
        }

        /** The years of a page: those in the title of its document, or in the heading of the page. */
        fun of(title: String, page: String): YearRange? = of(title) ?: page.trimStart().take(HEADING).takeIf { "©" !in it && !it.contains("copyright", ignoreCase = true) }?.let(::of)

        private const val HEADING = 160
    }
}
