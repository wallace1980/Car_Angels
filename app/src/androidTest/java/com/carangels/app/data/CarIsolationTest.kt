package com.carangels.app.data

import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Each car's documents, files and conversation must stay separate from every other car's. */
@RunWith(AndroidJUnit4::class)
class CarIsolationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).build()
    private var limit = 50
    private val garage = GarageRepository(database.dao(), GarageFiles(context), documentLimit = { limit })

    // The file provider only serves the garage folder, so the file to import has to sit there.
    private val source = File(context.filesDir, "garage/isolation-test.pdf").apply {
        parentFile?.mkdirs()
        writeText("%PDF-1.4 test")
    }
    private val sourceUri = FileProvider.getUriForFile(context, "${context.packageName}.files", source)

    @After fun cleanUp() = runBlocking {
        garage.deleteCar("test-a")
        garage.deleteCar("test-b")
        source.delete()
        database.close()
    }

    @Test fun deletingOneCarLeavesTheOtherUntouched() = runBlocking {
        for (id in listOf("test-a", "test-b")) {
            garage.saveCar(Car(id = id, name = id, createdAt = 0), listOf(CarSpec(id, SpecField.POWER, "power of $id")), newPhoto = null)
            garage.addDocument(id, sourceUri)
            garage.addMessage(id, ChatRole.OWNER, "question about $id")
        }
        val documentA = garage.observeDocuments("test-a").first().single()
        val documentB = garage.observeDocuments("test-b").first().single()
        assertEquals(DocumentKind.PDF, documentB.kind)

        garage.deleteCar("test-a")

        assertTrue(garage.observeDocuments("test-a").first().isEmpty())
        assertTrue(garage.observeMessages("test-a").first().isEmpty())
        assertFalse(garage.documentFile(documentA).exists())
        assertEquals(listOf(documentB), garage.observeDocuments("test-b").first())
        assertTrue(garage.observeSpecs("test-a").first().isEmpty())
        assertEquals("power of test-b", garage.observeSpecs("test-b").first().single().value)
        assertEquals("question about test-b", garage.observeMessages("test-b").first().single().text)
        assertEquals("%PDF-1.4 test", garage.documentFile(documentB).readText())
    }

    @Test fun editingACarKeepsItsDocuments() = runBlocking {
        val car = Car(id = "test-a", name = "Before", createdAt = 0)
        garage.saveCar(car, emptyList(), newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        garage.saveCar(car.copy(name = "After"), emptyList(), newPhoto = null)
        assertEquals(1, garage.observeDocuments("test-a").first().size)
    }

    @Test fun aFullGarageRefusesMoreDocuments() = runBlocking {
        limit = 1
        garage.saveCar(Car(id = "test-a", name = "A", createdAt = 0), emptyList(), newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        assertThrows(DocumentLimitException::class.java) { runBlocking { garage.addDocument("test-a", sourceUri) } }
        assertEquals(1, File(context.filesDir, "garage/test-a/documents").list()?.size)
    }
}
