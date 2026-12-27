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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** An owner who updates from version 0.2 must find every car, document and message again. */
@RunWith(AndroidJUnit4::class)
class Migration2To3Test {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule val helper = MigrationTestHelper(instrumentation, GarageDatabase::class.java)

    @After fun cleanUp() {
        instrumentation.targetContext.deleteDatabase(NAME)
    }

    @Test fun nothingIsLost() = runBlocking {
        helper.createDatabase(NAME, 2).use { db ->
            fun car(id: String, mileage: String) = db.execSQL(
                "INSERT INTO cars VALUES (?, ?, 'Jaguar', 'E-Type', 1967, '4.2', ?, 'CH1', 'Red', 'p.jpg', NULL, 86400000)", arrayOf(id, id, mileage),
            )
            car("km", "84,000 km")
            car("miles", "52000 miles")
            car("words", "unknown, engine rebuilt at 60000")
            car("empty", "")
            db.execSQL("INSERT INTO specs VALUES ('km', 'POWER', '265 hp')")
            db.execSQL("INSERT INTO documents VALUES ('d', 'km', 'Manual', 'PDF', 'application/pdf', 'd.pdf', 9, 1, 'READY', 1, 1)")
            db.execSQL("INSERT INTO pages VALUES (7, 'd', 'km', 1, 'valve clearance', 1)")
            db.execSQL("INSERT INTO messages VALUES (1, 'km', 'OWNER', 'How do I set the valves?', 10)")
            db.execSQL("INSERT INTO messages VALUES (2, 'km', 'ASSISTANT', 'Like this [1]', 20)")
            db.execSQL("INSERT INTO messages VALUES (3, 'miles', 'OWNER', 'Which oil?', 30)")
            db.execSQL("INSERT INTO message_pages VALUES (2, 0, 'd', 1)")
        }

        // Also compares every table with schemas/3.json.
        helper.runMigrationsAndValidate(NAME, 3, true, Migration2To3).close()

        val database = Room.databaseBuilder(instrumentation.targetContext, GarageDatabase::class.java, NAME).build()
        try {
            val dao = database.dao()
            assertEquals(4, dao.observeCars().first().size)
            val km = checkNotNull(dao.car("km"))
            assertEquals(84_000 to DistanceUnit.KM, km.odometerKm to km.unit)
            assertEquals("p.jpg", km.photo)
            val miles = checkNotNull(dao.car("miles"))
            assertEquals("52,000 mi", miles.unit.format(checkNotNull(miles.odometerKm), java.util.Locale.ENGLISH))
            val words = checkNotNull(dao.car("words"))
            assertNull(words.odometerKm)
            assertEquals("Red\nMileage: unknown, engine rebuilt at 60000", words.description)
            assertEquals("Red", dao.car("empty")?.description)
            assertEquals(84_000, database.service().observeOdometer("km").first().single().km)

            assertEquals("265 hp", dao.observeSpecs("km").first().single().value)
            assertEquals("Manual", dao.observeDocuments("km").first().single().title)
            val conversation = dao.observeConversations("km").first().single()
            assertEquals("How do I set the valves?", conversation.title)
            assertEquals(2, dao.observeMessages(conversation.id).first().size)
            assertEquals(1, dao.observeShownPages(conversation.id).first().size)
            assertEquals("Which oil?", dao.observeConversations("miles").first().single().title)
            assertEquals(0, dao.observeConversations("words").first().size)
        } finally {
            database.close()
        }
    }

    /** From version 0.3. Room writes this migration, and only adds tables. */
    @Test fun version3GetsNotesAndFoundFiles() = runBlocking {
        helper.createDatabase(NAME, 3).use { db ->
            db.execSQL("INSERT INTO cars (id, name, make, model, engine, unit, historic, chassisNumber, description, createdAt) VALUES ('a', 'A', '', '', '', 'KM', 0, '', '', 1)")
            db.execSQL("INSERT INTO websites (id, carId, url, addedAt, scannedAt, documentsFound) VALUES ('s', 'a', 'https://a.org', 1, 2, 3)")
        }
        helper.runMigrationsAndValidate(NAME, 4, true).close()

        val database = Room.databaseBuilder(instrumentation.targetContext, GarageDatabase::class.java, NAME).build()
        try {
            val dao = database.dao()
            val site = dao.observeWebSites("a").first().single()
            assertEquals(3, site.documentsFound)
            val file = SiteFile("s", "https://a.org/m.pdf", 0, "Manual", DocumentKind.PDF, "Page", null)
            dao.saveScan("s", listOf(file), at = 9)
            dao.saveScan("s", listOf(file), at = 10) // A second scan replaces the list.
            assertEquals(listOf(file), dao.observeSiteFiles("a").first())
            dao.deleteWebSite(site)
            assertEquals(0, dao.observeSiteFiles("a").first().size)
        } finally {
            database.close()
        }
    }

    /** From version 0.6. Documents stay usable while the app reads them again with the better reader. */
    @Test fun version4KeepsDocumentsAndReadsThemAgain() = runBlocking {
        helper.createDatabase(NAME, 4).use { db ->
            db.execSQL("INSERT INTO cars (id, name, make, model, engine, unit, historic, chassisNumber, description, createdAt) VALUES ('a', 'A', '', '', '', 'KM', 0, '', '', 1)")
            db.execSQL("INSERT INTO documents (id, carId, title, kind, mimeType, fileName, sizeBytes, addedAt, readState, pageCount, pagesRead) VALUES ('d', 'a', 'Manual', 'PDF', 'application/pdf', 'd.pdf', 9, 1, 'READY', 1, 1)")
            db.execSQL("INSERT INTO pages VALUES (7, 'd', 'a', 1, 'valve clearance', 1)")
        }
        helper.runMigrationsAndValidate(NAME, 5, true).close()

        val database = Room.databaseBuilder(instrumentation.targetContext, GarageDatabase::class.java, NAME).build()
        try {
            val document = database.dao().observeDocuments("a").first().single()
            assertEquals("Manual", document.title)
            assertEquals(false, document.studied)
            assertEquals("valve clearance", database.dao().pagesOf("d").single().text)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val NAME = "migration-test"
    }
}
