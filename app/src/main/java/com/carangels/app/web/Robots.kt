package com.carangels.app.web

/** The rules a website sets for programs in its robots.txt. Only those addressed to every program are used. */
class Robots private constructor(private val rules: List<Pair<Regex, Boolean>>) {
    /** The longest matching rule wins, as in the standard. [path] includes the query. */
    fun allows(path: String): Boolean =
        rules.filter { it.first.matchesAt(path, 0) }.maxByOrNull { it.first.pattern.length }?.second ?: true

    companion object {
        val NONE = Robots(emptyList())

        fun parse(text: String): Robots {
            val rules = mutableListOf<Pair<Regex, Boolean>>()
            var applies = false
            var readingAgents = false
            for (line in text.lines()) {
                val (key, value) = line.substringBefore('#').split(':', limit = 2)
                    .map(String::trim).takeIf { it.size == 2 } ?: continue
                when (key.lowercase()) {
                    "user-agent" -> {
                        if (!readingAgents) applies = false
                        readingAgents = true
                        if (value == "*") applies = true
                    }
                    "allow", "disallow" -> {
                        readingAgents = false
                        if (applies && value.isNotEmpty()) rules += pattern(value) to key.equals("allow", ignoreCase = true)
                    }
                    else -> readingAgents = false
                }
            }
            return Robots(rules)
        }

        private fun pattern(rule: String): Regex {
            val end = rule.endsWith('$')
            val parts = rule.removeSuffix("$").split('*').joinToString(".*") { Regex.escape(it) }
            return Regex(if (end) "$parts$" else parts)
        }
    }
}
