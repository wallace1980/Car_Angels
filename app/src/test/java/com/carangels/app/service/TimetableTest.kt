package com.carangels.app.service

import com.carangels.app.AppLanguage
import com.carangels.app.data.Car
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.data.ServiceWithRecords
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.service.ServiceText.Task
import com.carangels.app.service.Timetable.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimetableTest {
    private val today = LocalDate.of(2026, 12, 27)

    @Test fun `jobs below a heading get its interval`() {
        val page = """
            MAINTENANCE SCHEDULE
            Every 3,000 miles (5,000 km)
            1. Change the engine oil
            2. Check the brake fluid level
            Every 12,000 miles
            • Replace the spark plugs
            • Clean the fuel filter
            BODYWORK
        """.trimIndent()
        assertEquals(
            listOf(
                Task("Change the engine oil", 4_828, null), Task("Check the brake fluid level", 4_828, null),
                Task("Replace the spark plugs", 19_312, null), Task("Clean the fuel filter", 19_312, null),
            ),
            ScheduleReader.read(page),
        )
        assertTrue(ScheduleReader.score(page) > ScheduleReader.score("Torque of the wheel nuts: 130 Nm. The car weighs 1,200 kg."))
    }

    @Test fun `ticks of a chart become intervals`() {
        val chart = """
            km | 10 000 | 20 000 | 30 000 | 40 000
            Vidange moteur | x | x | x | x
            Remplacer les bougies | – | x | – | x
            Remplacer la courroie | – | – | – | x
        """.trimIndent()
        assertEquals(listOf(Task("Vidange moteur", 10_000, null), Task("Remplacer les bougies", 20_000, null), Task("Remplacer la courroie", 40_000, null)), ScheduleReader.read(chart))
        assertTrue("A chart is worth reading", ScheduleReader.score(chart) >= 5)
        assertEquals(Task("Change oil", 9_656, null), ScheduleReader.read("Miles x 1000 | 6 | 12 | 18\nChange oil | R | R | R").single())
    }

    @Test fun `single sentences are read, also in other languages`() {
        assertEquals(listOf(Task("Change the engine oil", 9_656, 6)), ScheduleReader.read("Change the engine oil every 6,000 miles or 6 months."))
        assertEquals(listOf(Task("Bremsflüssigkeit wechseln", null, 24)), ScheduleReader.read("Bremsflüssigkeit wechseln alle 2 Jahre"))
    }

    @Test fun `the first service of a new engine and plain distances are no intervals`() {
        assertTrue(ScheduleReader.read("First 500 miles\nChange the engine oil").isEmpty())
        assertTrue(ScheduleReader.read("The car was tested over 20,000 miles in 2 years.").isEmpty())
    }

    @Test fun `stories from a forum are no jobs`() {
        for (chat in listOf("Least an hour/month, I’d say those lubes are essentially good for life. Oil does", "Change the 10,000 mile service", "My mechanic told that the car never needed anything at all")) {
            assertFalse(chat, ScheduleReader.isJob(chat))
        }
        for (job in listOf("Change the engine oil", "Front wheel bearings", "Rear axle", "Examine the brake pads for wear and renew if necessary", "Bremsflüssigkeit wechseln")) {
            assertTrue(job, ScheduleReader.isJob(job))
        }
    }

    @Test fun `the first cell of a table names the job`() {
        assertEquals(listOf(Task("Tyre rotation", 10_000, null)), ScheduleReader.read("Tyre rotation | 10,000 km | High torque wears the rear tyres"))
        assertEquals(listOf(Task("Change the engine oil and the filter", 10_000, 12)), ScheduleReader.read("Every 10,000 km or 12 months: change the engine oil and the filter"))
        val long = ScheduleReader.read("Every 10,000 km change the engine oil and the oil filter element, and check the whole engine carefully for leaks").single()
        assertEquals("Change the engine oil and the oil filter element", long.title)
    }

    @Test fun `ranges and explanations do not get into the name`() {
        assertEquals(Task("Oil Changes", 4_828, null), ScheduleReader.read("Oil Changes: Every 3,000–5,000 miles. Use high-zinc, air-cooled-safe oil").single())
        assertEquals(Task("Valve adjustment", 19_312, 12), ScheduleReader.read("Valve adjustment | 12,000 to 15,000 miles or 12-18 months | \u0024300").single())
        assertFalse(ScheduleReader.isJob("Service"))
        assertFalse(ScheduleReader.isJob("Oil specification"))
    }

    @Test fun `only foreign names are translated, and the right years count`() {
        assertTrue(ServiceText.isIn("Minor service", AppLanguage.ENGLISH))
        assertFalse(ServiceText.isIn("Minor service", AppLanguage.FRENCH))
        assertFalse(ServiceText.isIn("Vidange du moteur", AppLanguage.ENGLISH))
        assertTrue(ServiceText.isOfTime(1970, "Porsche 911 1969-1973"))
        assertFalse(ServiceText.isOfTime(1970, "The 2019 Porsche 911"))
        assertFalse(ServiceText.isOfTime(null, "1970"))
        assertTrue(ServiceText.isOfTime(1975, "Porsche 911 (1965-89)"))
        assertFalse(ServiceText.isOfTime(1975, "Porsche 911 (1999-2005)"))
        assertTrue(ServiceText.isOfTime(1975, "Air-cooled 911 valve adjustment"))
        assertFalse(ServiceText.isOfTime(2015, "Better than a classic 911"))
    }

    private fun service(title: String, km: Int? = null, months: Int? = null, last: Pair<LocalDate, Int?>? = null) = ServiceWithRecords(
        ServiceItem(carId = "1", title = title, everyKm = km, everyMonths = months),
        listOfNotNull(last?.let { ServiceRecord(itemId = 0, doneOn = it.first, odometerKm = it.second, note = "") }),
        document = null,
    )

    private fun marks(table: Timetable, title: String) = table.rows.first { it.due.service.item.title == title }.marks

    @Test fun `the distance table shows every coming stop`() {
        val services = listOf(
            service("Oil", km = 5_000, last = today to 48_000),
            service("Plugs", km = 10_000, last = today to 45_000),
            service("Belt", km = 20_000, last = today to 20_000),
            service("Valves", km = 10_000),
        )
        val car = Car(id = "1", name = "x", odometerKm = 51_000, createdAt = 0)
        val table = checkNotNull(Timetable.byDistance(car, ServicePlan.of(services, 51_000, null, today)))
        assertEquals(listOf(55_000, 60_000, 65_000, 70_000), table.columns.take(4).map { it.distance })
        assertEquals(List(Timetable.STOPS) { Mark.DUE }, marks(table, "Oil"))
        assertEquals(listOf(Mark.DUE, Mark.NONE, Mark.DUE, Mark.NONE), marks(table, "Plugs").take(4))
        assertEquals(listOf(Mark.LATE, Mark.NONE, Mark.NONE, Mark.NONE, Mark.DUE), marks(table, "Belt").take(5))
        assertEquals(listOf(Mark.UNKNOWN, Mark.NONE, Mark.DUE), marks(table, "Valves").take(3))
        assertEquals(4, table.load.first())
        assertNull("Without an odometer there is no distance", Timetable.byDistance(car.copy(odometerKm = null), ServicePlan.of(services, null, null, today)))
    }

    @Test fun `a job that is late by date is late in both tables`() {
        val plan = ServicePlan.of(listOf(service("Oil", km = 5_000, months = 6, last = today.minusYears(1) to 50_000)), 51_000, null, today)
        val car = Car(id = "1", name = "x", odometerKm = 51_000, createdAt = 0)
        assertEquals(listOf(Mark.LATE, Mark.DUE), checkNotNull(Timetable.byDistance(car, plan)).rows.single().marks.take(2))
        assertEquals(Mark.LATE, checkNotNull(Timetable.byDate(plan, null, today)).rows.single().marks.first())
    }

    @Test fun `miles stay round`() {
        val km = DistanceUnit.MILES.toKm(3_000)
        val car = Car(id = "1", name = "x", unit = DistanceUnit.MILES, odometerKm = DistanceUnit.MILES.toKm(52_000), createdAt = 0)
        val table = checkNotNull(Timetable.byDistance(car, ServicePlan.of(listOf(service("Oil", km = km)), car.odometerKm, null, today)))
        assertEquals(listOf(54_000, 57_000), table.columns.take(2).map { it.distance })
    }

    @Test fun `the date table has a column for each quarter`() {
        val services = listOf(service("Oil", months = 6, last = today.minusMonths(1) to null), service("Coolant", months = 24, last = today.minusYears(3) to null))
        val table = checkNotNull(Timetable.byDate(ServicePlan.of(services, null, null, today), null, today))
        assertEquals(LocalDate.of(2026, 12, 1), table.columns.first().month)
        assertEquals(listOf(Mark.NONE, Mark.DUE, Mark.NONE, Mark.DUE), marks(table, "Oil").take(4))
        assertEquals(Mark.LATE, marks(table, "Coolant").first())
        assertNull(Timetable.byDate(emptyList(), null, today))
    }

    @Test fun `only details printed in the texts are filled in`() {
        val sources = listOf("Manual, 3" to "Capacity 4,235 cc. Three SU carburettors. 265 bhp at 5400 rpm.", "Web" to "Gearbox: 4 speed.")
        val fields = SpecText.fields(SpecGroup.ENGINE)
        val answer = """
            ENGINE | 4.2 L straight six | 1
            **DISPLACEMENT** | 4235 cc | 1
            | POWER | 300 bhp | 1 |
            FUEL_SYSTEM | three SU carburettors | 2
            IGNITION | not given | 1
            ENGINE_NUMBER | 123 | 1
        """.trimIndent()
        val found = SpecText.parse(answer, fields, engine = true, sources)
        assertEquals(listOf(SpecField.DISPLACEMENT to "4235 cc", SpecField.FUEL_SYSTEM to "three SU carburettors"), found.map { it.first to it.second })
        assertTrue(found.all { it.third == "Manual, 3" })
    }

    @Test fun `the numbers of the car are never asked for`() {
        val car = Car(id = "1", name = "Greta", make = "Porsche", model = "911 T", chassisNumber = "9110123456", createdAt = 0)
        for (group in SpecGroup.entries) {
            assertFalse(SpecText.fields(group).any { it.identifies })
            assertFalse("9110123456" in SpecText.question(car, SpecText.fields(group), true, listOf("text"), AppLanguage.FRENCH))
        }
    }
}
