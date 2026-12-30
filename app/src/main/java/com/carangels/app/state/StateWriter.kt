package com.carangels.app.state

import com.carangels.app.AppLanguage
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import com.carangels.app.UserException
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.CarArea
import com.carangels.app.data.PointLevel
import com.carangels.app.data.StateDao
import com.carangels.app.data.StateReport
import com.carangels.app.notes.NoteText

/**
 * Writes the summary of the state of a car.
 *
 * The app writes what the state is, what comes first and what nobody knows, from [CarCondition]. The model is asked
 * about one open point at a time and only adds why it matters. A small model that gets the whole list mixes the points
 * up and gives them other priorities. The smallest models are not asked at all: their explanations are often wrong.
 */
class StateWriter(private val dao: StateDao, private val llm: LlmEngine, private val language: LanguageSetting) {
    suspend fun write(car: Car, condition: CarCondition) {
        val words = language.resources()
        val text = PointText(words, car.unit)
        if (condition.points.isEmpty()) throw UserException("Nothing to write", R.string.problem_state)
        val model = (llm.state.value as? EngineState.Ready)?.model
        val explains = ModelCatalog.models.any { it.fileName == model && it.explains }
        val why = condition.open.take(if (explains) MAX_EXPLAINED else 0).associateWith { explanation(llm.answer(INSTRUCTIONS, question(car, text.title(it), language.current), limit = LIMIT)) }

        val open = condition.open.take(MAX_OPEN).mapIndexed { index, point ->
            val level = "${words.getString(point.level.label)}, ${words.getString(point.area.label)}"
            "${index + 1}. **${text.title(point).trimEnd('.')}** ($level). ${text.reason(point).replace("\n", ". ").trimEnd('.')}.${why[point]?.let { " $it" }.orEmpty()}"
        }
        val good = condition.areas.filter { it.level == PointLevel.GOOD }.joinToString(", ") { words.getString(it.area.label) }
        val silent = condition.areas.filter { it.level == PointLevel.UNKNOWN && it.area != CarArea.GENERAL }.joinToString(", ") { words.getString(it.area.label) }
        val unknown = condition.points.filter { it.level == PointLevel.UNKNOWN }.take(MAX_UNKNOWN).joinToString("; ") { text.title(it).trimEnd('.') }
        val report = buildString {
            appendLine("## ${words.getString(R.string.state_report_overall)}")
            appendLine("${words.getString(condition.level.overall)}.")
            if (good.isNotEmpty()) appendLine("- ${words.getString(R.string.state_report_good, good)}")
            if (open.isNotEmpty()) appendLine("\n## ${words.getString(R.string.state_first)}\n${open.joinToString("\n")}")
            if (silent.isNotEmpty() || unknown.isNotEmpty()) appendLine("\n## ${words.getString(R.string.state_report_unknown)}")
            if (silent.isNotEmpty()) appendLine("- ${words.getString(R.string.state_silent, silent)}")
            if (unknown.isNotEmpty()) appendLine("- ${words.getString(R.string.state_report_never, unknown)}")
            if (!explains && open.isNotEmpty()) appendLine("\n${words.getString(R.string.state_report_small)}")
        }.trim()
        dao.saveReport(StateReport(car.id, report, System.currentTimeMillis(), basis(condition)))
    }

    /** A summary in another language is out of date as well. */
    fun basis(condition: CarCondition) = "${language.current.tag}:${condition.basis}"

    companion object {
        private const val LIMIT = 260
        private const val MAX_OPEN = 8
        private const val MAX_EXPLAINED = 5
        private const val MAX_UNKNOWN = 5

        const val INSTRUCTIONS = "You are a master mechanic who explains one point of a collector car to its owner, in one plain sentence. The point is already judged: you never judge it again."

        fun question(car: Car, point: String, language: AppLanguage): String = """
            |The car: ${car.identity}
            |Not done yet, or not repaired yet: $point
            |
            |What damage or danger can follow when the owner leaves this undone? Answer with exactly one sentence in ${language.englishName}.
            |Name the part and the damage. No numbers, no dates, and nothing about how urgent it is.
            |Example for a worn fan belt: A worn fan belt can break, and then the engine overheats and the battery is no longer charged.
        """.trimMargin()

        /** All that the app decides itself, or that nobody can check: numbers, how bad it is, and that something is fine. */
        private val NOT_FOR_THE_MODEL = Regex(
            """\d|\[|\?|urgent|urgence|dringend|immediately|immédiatement|inmediatamente|immediatamente|sofort|do not drive|""" +
                """\bfine\b|\bgood\b|improv|performance|in order\b(?! to)|no (?:problem|risk|danger|need)|safe to|can wait|""" +
                """bon état|en ordre|amélior|performance|(?:aucun|pas de|sans) (?:risque|danger|problème)|peut attendre|""" +
                """buen estado|en orden|mejor|rendimiento|(?:ningún|sin) (?:riesgo|peligro|problema)|puede esperar|""" +
                """buono stato|in ordine|miglior|prestazion|(?:nessun|senza) (?:rischio|pericolo|problema)|può aspettare|""" +
                """in ordnung|gute[nm]? zustand|verbesser|kein(?:e|en)? (?:risiko|gefahr|problem)|ungefährlich|kann warten""",
            RegexOption.IGNORE_CASE,
        )

        /** The first sentence of an answer, or null when it says more than it was asked for. */
        fun explanation(answer: String): String? {
            val sentence = NoteText.sentences(answer.replace("**", "").replace(Regex("\\s+"), " ").trim().trimStart('-', '*', '•', ' ')).firstOrNull()?.trim() ?: return null
            if (sentence.length !in 30..260 || !sentence.endsWith('.') || NOT_FOR_THE_MODEL.containsMatchIn(sentence)) return null
            return sentence
        }
    }
}
