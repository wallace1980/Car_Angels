package com.carangels.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Work of garages: what is saved with it, changed with it and deleted with it. */
@RunWith(AndroidJUnit4::class)
class StateDaoTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule val helper = MigrationTestHelper(instrumentation, GarageDatabase::class.java)

    @After fun cleanUp() {
        instrumentation.targetContext.deleteDatabase(NAME)
    }

    private val day = LocalDate.of(2025, 3, 3)

    /** The garage of an owner who updates from 0.8, with one car, one service and one fault. */
    private fun updated(): GarageDatabase {
        helper.createDatabase(NAME, 6).use { db ->
            fun insert(table: String, vararg values: Pair<String, Any>) = db.execSQL("INSERT INTO $table (${values.joinToString { it.first }}) VALUES (${values.joinToString { "?" }})", values.map { it.second }.toTypedArray())
            insert("cars", "id" to "c", "name" to "Ada", "make" to "MG", "model" to "MGB", "year" to 1972, "engine" to "", "description" to "", "createdAt" to 1, "odometerKm" to 130_000, "unit" to "KM", "historic" to 0, "chassisNumber" to "")
            insert("odometer", "carId" to "c", "readOn" to day.minusYears(1).toEpochDay(), "km" to 130_000)
            insert("service_items", "id" to 4, "carId" to "c", "title" to "Oil change", "everyMonths" to 12)
            insert("service_records", "id" to 1, "itemId" to 4, "doneOn" to day.minusYears(1).toEpochDay(), "note" to "")
            insert("inspections", "id" to 2, "carId" to "c", "inspectedOn" to day.minusMonths(1).toEpochDay(), "result" to "PASSED")
            insert("inspection_faults", "id" to 5, "inspectionId" to 2, "description" to "Brake pads worn", "level" to "MAJOR", "fixed" to 0)
        }
        helper.runMigrationsAndValidate(NAME, 7, true).close()
        return Room.databaseBuilder(instrumentation.targetContext, GarageDatabase::class.java, NAME).build()
    }

    private fun work(id: Long = 0, km: Int? = 131_500) = OutService(id, "c", "Smith Motors", day, km, "Smith Motors", 57_600, "GBP", createdAt = 1)

    private fun item(kind: WorkKind, area: CarArea, text: String) = OutServiceItem(kind = kind, area = area, text = text)

    @Test fun workOfAGarageReachesTheRestOfTheHistory() = runBlocking {
        val database = updated()
        try {
            val dao = database.state()
            val file = BillFile("f", fileName = "f.jpg", mimeType = "image/jpeg", kind = DocumentKind.IMAGE, pageCount = 1)
            val items = listOf(item(WorkKind.SERVICED, CarArea.FLUIDS, "Oil change"), item(WorkKind.ADVISED, CarArea.TYRES, "Rear tyres worn"))
            val id = dao.save(work(), items, listOf(file), services = setOf(4), faults = setOf(5))

            val saved = dao.observeOutServices("c").first().single()
            assertEquals(items.map { it.text }, saved.items.map { it.text })
            assertEquals(listOf("f"), saved.files.map { it.id })
            val service = database.service().observeServices("c").first().single()
            assertEquals(day to 131_500, service.last?.doneOn to service.last?.odometerKm)
            assertEquals(131_500, database.dao().car("c")?.odometerKm)
            assertTrue(database.service().observeInspections("c").first().single().faults.single().fixed)

            // Changed: another distance, one item less and no service of the timetable.
            dao.save(work(id, km = 131_000), items.take(1), listOf(file), advice = setOf(saved.items[1].id))
            assertEquals(131_000, database.dao().car("c")?.odometerKm)
            assertEquals(1, dao.observeOutServices("c").first().single().items.size)
            assertEquals(day.minusYears(1), database.service().observeServices("c").first().single().last?.doneOn)

            dao.deleteOutService(id)
            assertTrue(dao.observeOutServices("c").first().isEmpty())
            assertEquals("Older records stay", 1, database.service().observeServices("c").first().single().records.size)
        } finally {
            database.close()
        }
    }

    @Test fun thereIsOneCorrectionForEachPoint() = runBlocking {
        val database = updated()
        try {
            val dao = database.state()
            fun point(level: PointLevel, replaces: String?) = StatePoint(carId = "c", area = CarArea.BRAKES, level = level, text = "Seen", notedOn = day, replaces = replaces)
            dao.savePoint(point(PointLevel.WATCH, "fault:5"))
            dao.savePoint(point(PointLevel.GOOD, "fault:5"))
            dao.savePoint(point(PointLevel.WATCH, null))
            dao.savePoint(point(PointLevel.WATCH, null))
            assertEquals(listOf("fault:5", null, null), dao.observePoints("c").first().map { it.replaces })
            assertEquals(PointLevel.GOOD, dao.observePoints("c").first().first().level)
            assertNull(dao.observeReport("c").first())
            dao.saveReport(StateReport("c", "All fine", 1, "a"))
            dao.saveReport(StateReport("c", "Not fine", 2, "b"))
            assertEquals("Not fine", dao.observeReport("c").first()?.text)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val NAME = "state-test.db"
    }
}
