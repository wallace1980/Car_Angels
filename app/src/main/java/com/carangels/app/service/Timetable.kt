package com.carangels.app.service

import com.carangels.app.data.Car
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * The coming services as a table: one row for each job, one column for each stop at the workshop.
 *
 * @param rows in the order of the plan it was made from
 */
class Timetable(val columns: List<Column>, val rows: List<Row>) {
    /** @param distance at the stop, in the unit of the car, or null in a table by date */
    data class Column(val distance: Int?, val month: LocalDate?)

    /** @param marks one for each column. */
    class Row(val due: Due, val marks: List<Mark>)

    enum class Mark {
        NONE,
        DUE,

        /** Should have been done already. Only in the first column. */
        LATE,

        /** Never logged, so it belongs to the next stop to be safe. Only in the first column. */
        UNKNOWN,
    }

    /** How many jobs each stop has. */
    val load: List<Int> get() = columns.indices.map { column -> rows.count { it.marks[column] != Mark.NONE } }

    companion object {
        const val STOPS = 8

        /** Stops at round distances from now on. Null when no job has a distance or the odometer is not known. */
        fun byDistance(car: Car, plan: List<Due>): Timetable? {
            val odometer = car.odometerKm?.let(car.unit::fromKm) ?: return null
            val jobs = plan.filter { it.service.item.everyKm != null }
            if (jobs.isEmpty()) return null
            fun interval(due: Due) = round(car.unit.fromKm(checkNotNull(due.service.item.everyKm)))
            val step = jobs.minOf(::interval).coerceAtLeast(500)
            val first = (odometer / step + 1) * step
            val columns = List(STOPS) { Column(first + it * step, null) }
            return Timetable(columns, jobs.map { due ->
                val every = interval(due)
                // A job can also be late by its months.
                val next = if (due.state == DueState.OVERDUE) odometer else due.service.last?.odometerKm?.let { car.unit.fromKm(it) + every }
                Row(due, marks(next, every, start = odometer, ends = columns.map { checkNotNull(it.distance) }))
            })
        }

        /** One column for each quarter of the next two years. Null when no job has a time or an expected date. */
        fun byDate(plan: List<Due>, kmPerYear: Int?, today: LocalDate): Timetable? {
            fun months(due: Due): Int? {
                val byDistance = due.service.item.everyKm?.let { km -> kmPerYear?.takeIf { it > 0 }?.let { (km * 12.0 / it).roundToInt().coerceAtLeast(1) } }
                return listOfNotNull(due.service.item.everyMonths, byDistance).minOrNull()
            }
            val jobs = plan.filter { months(it) != null }
            if (jobs.isEmpty()) return null
            val start = today.withDayOfMonth(1)
            val columns = List(STOPS) { Column(null, start.plusMonths(it * QUARTER)) }
            return Timetable(columns, jobs.map { due ->
                val next = due.expected?.let { ChronoUnit.MONTHS.between(start, it.withDayOfMonth(1)).toInt() + 1 }
                val late = due.state == DueState.OVERDUE
                Row(due, marks(if (late) 0 else next, checkNotNull(months(due)), start = 0, ends = columns.indices.map { (it + 1) * QUARTER.toInt() }))
            })
        }

        /**
         * @param next when the job is due, or null when it was never logged
         * @param start now, on the same scale as [ends], the end of each column
         */
        private fun marks(next: Int?, every: Int, start: Int, ends: List<Int>): List<Mark> {
            val open = if (next == null) Mark.UNKNOWN else if (next <= start) Mark.LATE else null
            // A job that is open now is done at the first stop, and counts from there.
            val from = if (open != null) ends.first() + every else checkNotNull(next)
            fun times(until: Int) = if (until < from) 0 else (until - from) / every + 1
            return ends.mapIndexed { index, end ->
                val before = if (index == 0) start else ends[index - 1]
                if (index == 0 && open != null) open else if (times(end) > times(before)) Mark.DUE else Mark.NONE
            }
        }

        private const val QUARTER = 3L

        /** 4,828 km is 3,000 miles: conversions leave small differences. */
        private fun round(distance: Int): Int = if (distance >= 1_000) (distance / 100.0).roundToInt() * 100 else distance.coerceAtLeast(1)
    }
}
