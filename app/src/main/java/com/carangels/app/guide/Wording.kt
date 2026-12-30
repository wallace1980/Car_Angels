package com.carangels.app.guide

import android.content.Context
import com.carangels.app.AppLanguage

/** The texts of a [Procedure] in one language. */
data class Wording(val name: String, val safety: List<String>, val tools: List<String>, val parts: List<String>, val stages: List<String>, val checks: List<String>) {
    /** Everything it says, so a check of values can tell its numbers from invented ones. */
    val text get() = (safety + tools + parts + stages + checks).joinToString("\n")

    companion object {
        /**
         * Reads a file of translations. A line with `@` begins a procedure. In the others the first letter tells what it
         * is: n name, s safety, t tool, p part, w stage of the work, c check. A line `=KEY text` holds a text that
         * several procedures use as `$KEY`.
         *
         * @return by [Procedure.key]
         */
        fun read(file: String): Map<String, Wording> {
            val shared = mutableMapOf<String, String>()
            val lines = linkedMapOf<String, MutableList<Pair<Char, String>>>()
            for (line in file.lines().filter { it.isNotBlank() }) when (line[0]) {
                '=' -> shared[line.substring(1).substringBefore(' ')] = line.substringAfter(' ').trim()
                '@' -> lines[line.substring(1).trim()] = mutableListOf()
                else -> lines.values.last() += line[0] to line.drop(1).trim().let { if (it.startsWith('$')) shared.getValue(it.drop(1)) else it }
            }
            return lines.mapValues { (_, all) ->
                fun of(kind: Char) = all.filter { it.first == kind }.map { it.second }
                Wording(of('n').firstOrNull().orEmpty(), of('s'), of('t'), of('p'), of('w'), of('c'))
            }
        }
    }
}

/** The procedures in the language of the owner. */
class ProcedureTexts(private val app: Context) {
    private val read = HashMap<AppLanguage, Map<String, Wording>>()

    /** The procedure whose stages a card has as its [steps], and the language they are in. Null when they come from somewhere else. */
    fun find(steps: List<String>): Pair<Procedure, AppLanguage>? {
        for (language in AppLanguage.entries) for (procedure in Procedures.library) {
            val stages = of(procedure, language).stages
            if (stages.size == steps.size && steps.first().startsWith(stages.first()) && steps.last().startsWith(stages.last())) return procedure to language
        }
        return null
    }

    @Synchronized
    fun of(procedure: Procedure, language: AppLanguage): Wording {
        if (language == AppLanguage.ENGLISH) return procedure.wording
        val all = read.getOrPut(language) { Wording.read(app.assets.open("procedures/${language.tag}.txt").bufferedReader().use { it.readText() }) }
        return all.getValue(procedure.key)
    }
}
