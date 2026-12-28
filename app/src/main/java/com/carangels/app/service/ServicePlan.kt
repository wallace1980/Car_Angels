package com.carangels.app.service

import com.carangels.app.data.OdometerReading
import com.carangels.app.data.ServiceWithRecords
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class DueState { OVERDUE, SOON, OK, NEVER_LOGGED }

/**
 * How far one job is into its interval.
 *
 * @param used the part of the interval that has passed: 1 means due now
 * @param kmLeft and [date] are what the interval says; either can be null
 * @param expected the earlier of [date] and the day the distance runs out at the car's usual yearly distance
 */
data class Due(
    val service: ServiceWithRecords,
    val state: DueState,
    val used: Float,
    val kmLeft: Int?,
    val date: LocalDate?,
    val expected: LocalDate?,
)

object ServicePlan {
    /** The essential services of [CarJob] first, in its order. The others follow, most urgent first. */
    fun byImportance(plan: List<Due>): List<Due> = plan.sortedBy { importance(it.service.item.title) }

    fun isEssential(title: String): Boolean = CarJob.of(title) != null

    private fun importance(title: String): Int = CarJob.of(title)?.ordinal ?: CarJob.entries.size

    private const val SOON = 0.9f

    /** Most urgent first. Jobs that were never logged come last, because nothing is known about them. */
    fun of(services: List<ServiceWithRecords>, odometerKm: Int?, kmPerYear: Int?, today: LocalDate): List<Due> =
        services.map { due(it, odometerKm, kmPerYear, today) }
            .sortedWith(compareBy<Due> { it.state == DueState.NEVER_LOGGED }.thenByDescending { it.used }.thenBy { it.service.item.title })

    private fun due(service: ServiceWithRecords, odometerKm: Int?, kmPerYear: Int?, today: LocalDate): Due {
        val item = service.item
        val last = service.last ?: return Due(service, DueState.NEVER_LOGGED, 0f, null, null, null)

        // The distance comes from the latest time it was noted, which need not be the last time the job was done.
        val kmLeft = if (item.everyKm != null && odometerKm != null && last.odometerKm != null) {
            last.odometerKm + item.everyKm - odometerKm
        } else {
            null
        }
        val date = item.everyMonths?.let { last.doneOn.plusMonths(it.toLong()) }

        val byDistance = kmLeft?.let { 1f - it.toFloat() / checkNotNull(item.everyKm) }
        val byTime = date?.let {
            ChronoUnit.DAYS.between(last.doneOn, today).toFloat() / ChronoUnit.DAYS.between(last.doneOn, it).coerceAtLeast(1)
        }
        val used = listOfNotNull(byDistance, byTime).maxOrNull()
            ?: return Due(service, DueState.NEVER_LOGGED, 0f, null, null, null)
        val distanceRunsOut = if (kmLeft != null && kmPerYear != null && kmPerYear > 0) {
            today.plusDays((kmLeft * 365L / kmPerYear).coerceIn(-36_500, 36_500))
        } else {
            null
        }
        return Due(
            service,
            state = if (used >= 1f) DueState.OVERDUE else if (used >= SOON) DueState.SOON else DueState.OK,
            used = used.coerceAtLeast(0f),
            kmLeft = kmLeft,
            date = date,
            expected = listOfNotNull(distanceRunsOut, date).minOrNull(),
        )
    }

    /** The usual yearly distance, or null until readings are at least two months apart. */
    fun kmPerYear(readings: List<OdometerReading>): Int? {
        val sorted = readings.sortedBy { it.readOn }
        val first = sorted.firstOrNull() ?: return null
        val last = sorted.last()
        val days = ChronoUnit.DAYS.between(first.readOn, last.readOn)
        if (days < 60 || last.km <= first.km) return null
        return ((last.km - first.km) * 365.0 / days).roundToInt()
    }
}
