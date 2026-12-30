package com.carangels.app.state

import android.content.res.Resources
import com.carangels.app.R
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.PageSearch
import com.carangels.app.data.PointLevel
import com.carangels.app.service.Due
import com.carangels.app.service.DueState
import com.carangels.app.ui.car.service.label
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What a level means for the whole car. */
val PointLevel.overall: Int
    get() = when (this) {
        PointLevel.URGENT -> R.string.state_overall_urgent
        PointLevel.ACT -> R.string.state_overall_act
        PointLevel.WATCH -> R.string.state_overall_watch
        PointLevel.GOOD -> R.string.state_overall_good
        PointLevel.UNKNOWN -> R.string.state_overall_unknown
    }

/** The words for the points of a [CarCondition] in the language of [words]. */
class PointText(private val words: Resources, private val unit: DistanceUnit) {
    private val locale: Locale = words.configuration.locales[0]
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    private fun LocalDate.shown(): String = date.format(this)

    /** What it is about. The words of the owner replace those of the app. */
    fun title(point: Point): String = point.own?.text?.takeIf { it.isNotBlank() } ?: when (val fact = point.fact) {
        is Fact.Service -> fact.due.service.item.title
        is Fact.Fault -> fact.fault.description
        is Fact.Inspection -> words.getString(R.string.inspection_generic)
        is Fact.Work -> fact.item.text
        Fact.Own -> ""
    }

    /** Why it has its level, and where that is known from. */
    fun reason(point: Point): String {
        val from = when (val fact = point.fact) {
            is Fact.Service -> "${words.getString(fact.due.state.label)}. ${due(fact.due)}".trim()
            is Fact.Fault -> words.getString(R.string.state_from_fault, words.getString(fact.fault.level.label), fact.inspectedOn.shown())
            is Fact.Inspection -> when {
                fact.until == null -> words.getString(R.string.inspection_retest)
                fact.until.isBefore(LocalDate.now()) -> words.getString(R.string.inspection_expired, fact.until.shown())
                else -> words.getString(R.string.inspection_due, fact.until.shown())
            }
            is Fact.Work -> listOfNotNull(words.getString(fact.item.kind.label), fact.service.doneOn.shown(), fact.service.odometerKm?.let { unit.format(it, locale) }, fact.service.garage.takeIf { it.isNotBlank() }).joinToString(" · ")
            Fact.Own -> null
        }
        val own = point.own?.let { words.getString(R.string.state_from_owner, it.notedOn.shown()) }
        return listOfNotNull(from, own).joinToString("\n")
    }

    private fun due(due: Due): String = when {
        due.state == DueState.NEVER_LOGGED -> words.getString(R.string.due_never_body)
        due.kmLeft != null && due.kmLeft < 0 -> words.getString(R.string.due_over, unit.format(-due.kmLeft, locale))
        due.date != null && due.date.isBefore(LocalDate.now()) -> words.getString(R.string.due_was, due.date.shown())
        due.kmLeft != null -> words.getString(R.string.due_in, unit.format(due.kmLeft, locale))
        due.date != null -> words.getString(R.string.due_by, due.date.shown())
        else -> ""
    }

    fun line(point: Point): String = "${title(point)} (${reason(point).replace("\n", ". ")})"

    /**
     * What garages did on this car, for the assistant: the lines about [question] first, and then the newest.
     *
     * @param belongs leaves out work on other parts
     * @return one line for each piece of work, such as "12 Mar 2024, 84,000 km, Smith Motors: Replaced: front brake pads"
     */
    fun history(work: List<OutServiceWithItems>, question: String, most: Int = MAX_HISTORY, belongs: (String) -> Boolean = { true }): List<String> {
        val search = PageSearch.forQuestion(question)
        return work.flatMap { done -> done.items.map { done.service to it } }.filter { belongs(it.second.text) }
            .sortedWith(compareByDescending<Pair<com.carangels.app.data.OutService, com.carangels.app.data.OutServiceItem>> { search.matches(it.second.text) }.thenByDescending { it.first.doneOn })
            .take(most).map { (service, item) ->
                val place = listOfNotNull(service.doneOn.shown(), service.odometerKm?.let { unit.format(it, locale) }, service.garage.takeIf { it.isNotBlank() }).joinToString(", ")
                "$place: ${words.getString(item.kind.label)}: ${item.text}"
            }
    }

    private companion object {
        const val MAX_HISTORY = 8
    }
}
