package com.carangels.app.service

import com.carangels.app.data.Car
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionResult
import com.carangels.app.data.OdometerReading
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.data.ServiceWithRecords
import com.carangels.app.ui.car.service.niceTicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ServiceTest {
    private val today = LocalDate.of(2026, 12, 25)

    private fun service(title: String, km: Int? = null, months: Int? = null, last: Pair<LocalDate, Int?>? = null) = ServiceWithRecords(
        ServiceItem(carId = "1", title = title, everyKm = km, everyMonths = months),
        listOfNotNull(last?.let { ServiceRecord(itemId = 0, doneOn = it.first, odometerKm = it.second, note = "") }),
        document = null,
    )

    private fun plan(vararg services: ServiceWithRecords, km: Int? = 50_000, perYear: Int? = 3_650) =
        ServicePlan.of(services.toList(), km, perYear, today)

    @Test fun `the most urgent service comes first and unknown ones last`() {
        val plan = plan(
            service("Unknown", km = 5_000),
            service("Fine", km = 10_000, last = today to 49_000),
            service("Late", km = 5_000, last = today.minusYears(2) to 44_000),
            service("Soon", months = 12, last = today.minusDays(350) to null),
        )
        assertEquals(listOf("Late", "Soon", "Fine", "Unknown"), plan.map { it.service.item.title })
        assertEquals(listOf(DueState.OVERDUE, DueState.SOON, DueState.OK, DueState.NEVER_LOGGED), plan.map { it.state })
        assertEquals(-1_000, plan[0].kmLeft)
    }

    @Test fun `whichever comes first decides`() {
        val due = plan(service("Oil", km = 5_000, months = 12, last = today.minusMonths(2) to 49_000)).single()
        assertEquals(4_000, due.kmLeft)
        // 4000 km at 3650 km a year would take longer than the ten months that are left.
        assertEquals(today.plusMonths(10), due.expected)
        val byDistance = plan(service("Oil", km = 5_000, months = 24, last = today to 46_000)).single()
        assertEquals(today.plusDays(100), byDistance.expected)
    }

    @Test fun `without an odometer a distance cannot be followed`() {
        assertEquals(DueState.NEVER_LOGGED, plan(service("Oil", km = 5_000, last = today to 1_000), km = null).single().state)
    }

    @Test fun `the yearly distance needs two months of readings`() {
        fun reading(date: LocalDate, km: Int) = OdometerReading("1", date, km)
        assertEquals(4_000, ServicePlan.kmPerYear(listOf(reading(today, 14_000), reading(today.minusDays(365), 10_000))))
        assertNull(ServicePlan.kmPerYear(listOf(reading(today, 14_000), reading(today.minusDays(10), 10_000))))
        assertNull(ServicePlan.kmPerYear(emptyList()))
    }

    @Test fun `only intervals printed on the page are accepted`() {
        val page = "Every 3,000 miles (5.000 km) change the engine oil. Every 6 months check the brake fluid. Grease the car yearly."
        val answer = """
            1. Change engine oil | 3000 | miles
            - Check brake fluid | 6 | months
            Replace the coolant | 24 | months
            Grease | 1 | year
            Engine number | 9 | cylinders
            NONE
        """.trimIndent()
        assertEquals(
            listOf(
                ServiceText.Task("Change engine oil", 4_828, null),
                ServiceText.Task("Check brake fluid", null, 6),
                ServiceText.Task("Grease", null, 12),
            ),
            ServiceText.parse(answer, page),
        )
    }

    @Test fun `a web page has to name the model`() {
        assertTrue(ServiceText.names("E-Type", "1967 Jaguar E Type service"))
        assertTrue(ServiceText.names("E-Type", "https://a.org/jaguar/e-type/1967"))
        assertFalse(ServiceText.names("E-Type", "Jaguar maintenance schedule: engine type and more"))
        assertTrue(ServiceText.names("911 T", "Porsche 911 maintenance"))
        assertFalse(ServiceText.names("911 T", "Porsche 9114 parts"))
        assertTrue(ServiceText.names("XK 120", "XK120 lubrication"))
        assertFalse(ServiceText.names("XK 120", "XK 8 servicing"))
    }

    @Test fun `distance and time of one job are joined`() {
        val page = "Vidange moteur : tous les 5 000 km ou 12 mois"
        assertEquals(
            listOf(ServiceText.Task("Vidange", 5_000, 12)),
            ServiceText.parse("Vidange | 5000 | km\nvidange | 12 | months", page),
        )
    }

    @Test fun `inspection rules follow country, age and registration`() {
        fun rule(country: String?, year: Int?, historic: Boolean = false) =
            InspectionRules.forCar(Car(id = "1", name = "x", country = country, year = year, historic = historic, createdAt = 0), today)
        assertEquals(5, rule("FR", 1967, historic = true)?.years)
        assertEquals(2, rule("FR", 1967)?.years)
        assertEquals(true, rule("FR", 1955, historic = true)?.exempt)
        assertEquals(true, rule("GB", 1967)?.exempt)
        assertEquals(1, rule("GB", 1995)?.years)
        assertEquals(2, rule("DE", 1967, historic = true)?.years)
        assertEquals(3, rule("ES", 1984, historic = true)?.years)
        assertEquals(true, rule("NL", 1967)?.exempt)
        assertEquals(false, rule("GB", null)?.exempt)
        assertNull(rule("JP", 1967))
        assertNull(rule(null, 1967))
    }

    @Test fun `the certificate wins over the rule`() {
        val rule = InspectionRule("Test", years = 2)
        fun inspection(result: InspectionResult, until: LocalDate?) =
            Inspection(carId = "1", inspectedOn = today, odometerKm = null, result = result, validUntil = until)
        assertEquals(today.plusYears(2), InspectionRules.nextDue(inspection(InspectionResult.PASSED, null), rule))
        assertEquals(today.plusDays(9), InspectionRules.nextDue(inspection(InspectionResult.PASSED, today.plusDays(9)), rule))
        assertNull(InspectionRules.nextDue(inspection(InspectionResult.FAILED, null), rule))
        assertNull(InspectionRules.nextDue(inspection(InspectionResult.PASSED, null), rule.copy(exempt = true)))
        assertNull(InspectionRules.nextDue(null, rule))
        val old = inspection(InspectionResult.PASSED, today.minusDays(1))
        assertEquals(today.minusDays(1), InspectionRules.nextDue(old, rule, today))
        assertNull(InspectionRules.nextDue(old, rule.copy(exempt = true), today))
    }

    @Test fun `chart lines are round numbers around the data`() {
        for ((min, max) in listOf(0 to 0, 5 to 6, 84_000 to 84_010, 52_195 to 58_000, 0 to 999_999)) {
            val ticks = niceTicks(min, max)
            assertTrue("$ticks", ticks.first() <= min && ticks.last() >= max && ticks.size in 2..6)
        }
        assertEquals(listOf(50_000, 52_000, 54_000, 56_000), niceTicks(50_500, 55_000))
    }
}
