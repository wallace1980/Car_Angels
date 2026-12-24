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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Each car's documents, files and conversation must stay separate from every other car's. */
@RunWith(AndroidJUnit4::class)
class CarIsolationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).build()
    private val garage = GarageRepository(database.dao(), GarageFiles(context))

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
            garage.saveCar(Car(id = id, name = id, createdAt = 0), newPhoto = null)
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
        assertEquals("question about test-b", garage.observeMessages("test-b").first().single().text)
        assertEquals("%PDF-1.4 test", garage.documentFile(documentB).readText())
    }

    @Test fun editingACarKeepsItsDocuments() = runBlocking {
        val car = Car(id = "test-a", name = "Before", createdAt = 0)
        garage.saveCar(car, newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        garage.saveCar(car.copy(name = "After"), newPhoto = null)
        assertEquals(1, garage.observeDocuments("test-a").first().size)
    }
}
