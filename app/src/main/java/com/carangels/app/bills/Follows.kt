package com.carangels.app.bills

import com.carangels.app.data.InspectionFault
import com.carangels.app.data.OutServiceItem
import com.carangels.app.data.PageSearch
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.WorkKind
import com.carangels.app.service.CarJob

/**
 * What the work of a garage means for the rest of the car's history. The app only proposes it, and the owner decides.
 *
 * @param sure ticked from the start
 * @param possible offered, but not ticked
 */
data class Follows(val sure: Set<Long>, val possible: Set<Long>) {
    companion object {
        private const val SURE = 0.6
        private const val POSSIBLE = 0.3
        private val DONE = setOf(WorkKind.REPLACED, WorkKind.REPAIRED, WorkKind.SERVICED)

        /** The services of the timetable that are done with it. */
        fun services(work: List<WorkLine>, timetable: List<ServiceItem>): Follows {
            val sure = mutableSetOf<Long>()
            val possible = mutableSetOf<Long>()
            for (service in timetable) {
                val job = CarJob.of(service.title)
                val lines = work.filter { it.kind in DONE || it.kind == WorkKind.CHECKED && job?.isChange != true }
                if (job != null) {
                    if (lines.none { job in CarJob.all(it.text) }) continue
                    // New pads in front are not a look at the whole brake system.
                    if (job.isOneJob) sure += service.id else possible += service.id
                } else {
                    val name = PageSearch.forQuestion(service.title)
                    if (!name.isEmpty && lines.any { name.matches(it.text) == name.size }) {
                        if (BillText.kind(service.title, WorkKind.SERVICED) == WorkKind.CHECKED) possible += service.id else sure += service.id
                    }
                }
            }
            return Follows(sure, possible)
        }

        /** The faults of the last inspection that it repaired. */
        fun faults(work: List<WorkLine>, faults: List<InspectionFault>): Follows = matching(work, faults.map { it.id to it.description })

        /** The advice of earlier bills that it followed. */
        fun advice(work: List<WorkLine>, advice: List<OutServiceItem>): Follows = matching(work, advice.map { it.id to it.text })

        private fun matching(work: List<WorkLine>, texts: List<Pair<Long, String>>): Follows {
            val done = work.filter { it.kind in DONE }
            /** Words such as "worn" are only in the text of the fault, so not all of them have to match. */
            fun share(text: String): Double {
                val search = PageSearch.forQuestion(text)
                val most = done.maxOfOrNull { search.matches(it.text) } ?: 0
                return if (search.isEmpty || most < minOf(2, search.size)) 0.0 else most.toDouble() / search.size
            }
            val shares = texts.map { (id, text) -> id to share(text) }
            return Follows(shares.filter { it.second >= SURE }.map { it.first }.toSet(), shares.filter { it.second >= POSSIBLE && it.second < SURE }.map { it.first }.toSet())
        }
    }
}
