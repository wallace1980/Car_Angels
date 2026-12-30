package com.carangels.app.state

import com.carangels.app.data.CarArea
import com.carangels.app.data.FaultLevel
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.InspectionResult
import com.carangels.app.data.InspectionWithFaults
import com.carangels.app.data.OutService
import com.carangels.app.data.OutServiceItem
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.PointLevel
import com.carangels.app.data.StatePoint
import com.carangels.app.data.WorkKind
import com.carangels.app.service.CarJob
import com.carangels.app.service.Due
import com.carangels.app.service.DueState
import java.time.LocalDate

/** Where a point comes from. */
sealed interface Fact {
    /** A service of the timetable. */
    data class Service(val due: Due) : Fact

    /** An open fault of the last official inspection. */
    data class Fault(val fault: InspectionFault, val inspectedOn: LocalDate) : Fact

    /** @param until when the last one ends, or null when the car failed and needs a retest */
    data class Inspection(val until: LocalDate?) : Fact

    /** Work of a garage, or advice it gave. */
    data class Work(val item: OutServiceItem, val service: OutService) : Fact

    /** Only the owner knows. */
    data object Own : Fact
}

/**
 * One thing that is known about the car, or that is not known.
 *
 * @param key names it for corrections by the owner. It holds the situation, so a correction ends when that changes.
 * @param own what the owner says instead, or their own point
 */
data class Point(val key: String, val area: CarArea, val level: PointLevel, val fact: Fact, val own: StatePoint? = null)

data class AreaState(val area: CarArea, val level: PointLevel, val points: List<Point>) {
    val unknown get() = points.count { it.level == PointLevel.UNKNOWN }
}

/**
 * The state of a whole car. Only rules decide about it, never a model: each point comes from the timetable, the last
 * inspection, the work of garages or the owner, and says so. A section is as good as its worst point.
 */
class CarCondition(val points: List<Point>) {
    /** Every section of a car, in the order of [CarArea]. The one for the whole car only when there is something about it. */
    val areas: List<AreaState> = CarArea.entries.mapNotNull { area ->
        val own = points.filter { it.area == area }.sortedByDescending { it.level }
        if (area == CarArea.GENERAL && own.isEmpty()) null else AreaState(area, own.firstOrNull()?.level ?: PointLevel.UNKNOWN, own)
    }

    val level: PointLevel = points.maxOfOrNull { it.level } ?: PointLevel.UNKNOWN

    /** What needs attention, most urgent first. */
    val open: List<Point> = points.filter { it.level > PointLevel.GOOD }.sortedByDescending { it.level }

    /** Changes with every point, so a summary written before can be recognised. */
    val basis: String = points.map { "${it.key}|${it.level}|${it.own?.text.orEmpty()}" }.sorted().joinToString("\n").hashCode().toString(16) + "-" + points.size

    companion object {
        /** After this, work of a garage says little about how the part is now. */
        private const val WORK_YEARS = 4L
        private const val CHECK_YEARS = 2L
        private const val INSPECTION_SOON_DAYS = 60L

        /** A fault here can cause an accident, so advice about it does not wait. */
        private val SAFETY = setOf(CarArea.BRAKES, CarArea.CHASSIS, CarArea.TYRES)

        /**
         * @param inspections newest first
         * @param nextInspection when the last one ends
         */
        fun of(
            plan: List<Due>, inspections: List<InspectionWithFaults>, nextInspection: LocalDate?, work: List<OutServiceWithItems>, own: List<StatePoint>, today: LocalDate = LocalDate.now(),
        ): CarCondition {
            val found = services(plan) + inspection(inspections.firstOrNull(), nextInspection, today) + garages(work, today)
            val corrections = own.filter { it.replaces != null }.associateBy { it.replaces }
            val corrected = found.distinctBy { it.key }.mapNotNull { point ->
                val said = corrections[point.key] ?: return@mapNotNull point
                if (said.hidden) null else point.copy(area = said.area, level = said.level, own = said)
            }
            return CarCondition(corrected + own.filter { it.replaces == null }.map { Point("own:${it.id}", it.area, it.level, Fact.Own, it) })
        }

        private fun services(plan: List<Due>): List<Point> = plan.map { due ->
            val job = CarJob.of(due.service.item.title)
            val level = when (due.state) {
                // A timing belt that breaks destroys most engines.
                DueState.OVERDUE -> if (job == CarJob.TIMING_BELT) PointLevel.URGENT else PointLevel.ACT
                DueState.SOON -> PointLevel.WATCH
                DueState.OK -> PointLevel.GOOD
                DueState.NEVER_LOGGED -> PointLevel.UNKNOWN
            }
            Point("service:${due.service.item.id}:${due.state}:${due.service.last?.doneOn ?: ""}", job?.let(CarAreas::of) ?: CarAreas.of(due.service.item.title), level, Fact.Service(due))
        }

        private fun inspection(last: InspectionWithFaults?, next: LocalDate?, today: LocalDate): List<Point> {
            if (last == null) return emptyList()
            val id = last.inspection.id
            val faults = last.faults.filterNot { it.fixed }.map { fault ->
                val level = when (fault.level) {
                    FaultLevel.MINOR -> PointLevel.WATCH
                    FaultLevel.MAJOR -> PointLevel.ACT
                    FaultLevel.DANGEROUS -> PointLevel.URGENT
                }
                Point("fault:${fault.id}", CarAreas.of(fault.description), level, Fact.Fault(fault, last.inspection.inspectedOn))
            }
            val whole = when {
                last.inspection.result == InspectionResult.FAILED -> Point("inspection:$id:failed", CarArea.GENERAL, PointLevel.ACT, Fact.Inspection(null))
                next == null -> null
                next.isBefore(today) -> Point("inspection:$id:over", CarArea.GENERAL, PointLevel.ACT, Fact.Inspection(next))
                next.isBefore(today.plusDays(INSPECTION_SOON_DAYS)) -> Point("inspection:$id:soon", CarArea.GENERAL, PointLevel.WATCH, Fact.Inspection(next))
                else -> Point("inspection:$id:ok", CarArea.GENERAL, PointLevel.GOOD, Fact.Inspection(next))
            }
            return faults + listOfNotNull(whole)
        }

        private fun garages(work: List<OutServiceWithItems>, today: LocalDate): List<Point> = work.flatMap { done ->
            val service = done.service
            done.items.mapNotNull { item ->
                val level = when (item.kind) {
                    WorkKind.ADVISED -> if (item.settled) return@mapNotNull null else if (item.area in SAFETY || CarJob.of(item.text) == CarJob.TIMING_BELT) PointLevel.ACT else PointLevel.WATCH
                    WorkKind.CHECKED -> if (service.doneOn.isBefore(today.minusYears(CHECK_YEARS))) return@mapNotNull null else PointLevel.GOOD
                    else -> if (service.doneOn.isBefore(today.minusYears(WORK_YEARS))) return@mapNotNull null else PointLevel.GOOD
                }
                Point("work:${service.id}:${item.kind}:${item.text.lowercase()}", item.area, level, Fact.Work(item, service))
            }
        }
    }
}
