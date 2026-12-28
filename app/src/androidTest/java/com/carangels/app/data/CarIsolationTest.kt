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
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Each car's documents, files and conversation must stay separate from every other car's. */
@RunWith(AndroidJUnit4::class)
class CarIsolationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).build()
    private var limit = 50
    private var conversationLimit = 5
    private var carLimit = 2
    private val garage = GarageRepository(database.dao(), GarageFiles(context), carLimit = { carLimit }, documentLimit = { limit }, conversationLimit = { conversationLimit })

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

    @Test fun aFullGarageRefusesANewCarButKeepsAndEditsTheOthers() = runBlocking {
        carLimit = 1
        val car = Car(id = "test-a", name = "A", createdAt = 0)
        garage.saveCar(car, emptyList(), newPhoto = null)
        try {
            garage.saveCar(Car(id = "test-b", name = "B", createdAt = 0), emptyList(), newPhoto = null)
            fail("The garage was full")
        } catch (_: CarLimitException) {
        }
        assertEquals(null, garage.car("test-b"))
        // After a refund there can be more cars than the plan allows. They all stay usable.
        carLimit = 0
        garage.saveCar(car.copy(name = "New name"), emptyList(), newPhoto = null)
        assertEquals("New name", garage.car("test-a")?.name)
    }

    @Test fun deletingOneCarLeavesTheOtherUntouched() = runBlocking {
        for (id in listOf("test-a", "test-b")) {
            garage.saveCar(Car(id = id, name = id, createdAt = 0), listOf(CarSpec(id, SpecField.POWER, "power of $id")), newPhoto = null)
            garage.addDocument(id, sourceUri)
            val conversation = garage.startConversation(id, "chat about $id", useWeb = false)
            garage.addMessage(conversation, ChatRole.OWNER, "question about $id")
            garage.addWebSite(id, "https://example.org")
            garage.addNote(id, "note of $id") { it.writeText("%PDF note"); 1 }
        }
        val documentA = garage.observeDocuments("test-a").first().single()
        val documentB = garage.observeDocuments("test-b").first().single()
        assertEquals(DocumentKind.PDF, documentB.kind)

        garage.deleteCar("test-a")

        assertTrue(garage.observeDocuments("test-a").first().isEmpty())
        assertTrue(garage.observeConversations("test-a").first().isEmpty())
        assertTrue(garage.observeWebSites("test-a").first().isEmpty())
        assertFalse(garage.documentFile(documentA).exists())
        assertTrue(garage.observeNotes("test-a").first().isEmpty())
        assertEquals("%PDF note", garage.noteFile(garage.observeNotes("test-b").first().single()).readText())
        assertEquals(listOf(documentB), garage.observeDocuments("test-b").first())
        assertTrue(garage.observeSpecs("test-a").first().isEmpty())
        assertEquals("power of test-b", garage.observeSpecs("test-b").first().single().value)
        val conversation = garage.observeConversations("test-b").first().single()
        assertEquals("question about test-b", garage.observeMessages(conversation.id).first().single().text)
        assertEquals(1, garage.observeWebSites("test-b").first().size)
        assertEquals("%PDF-1.4 test", garage.documentFile(documentB).readText())
    }

    @Test fun editingACarKeepsItsDocuments() = runBlocking {
        val car = Car(id = "test-a", name = "Before", createdAt = 0)
        garage.saveCar(car, emptyList(), newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        garage.saveCar(car.copy(name = "After"), emptyList(), newPhoto = null)
        assertEquals(1, garage.observeDocuments("test-a").first().size)
    }

    @Test fun aFullCarRefusesMoreDocumentsButTheOtherCarDoesNot() = runBlocking {
        limit = 1
        for (id in listOf("test-a", "test-b")) garage.saveCar(Car(id = id, name = id, createdAt = 0), emptyList(), newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        assertThrows(DocumentLimitException::class.java) { runBlocking { garage.addDocument("test-a", sourceUri) } }
        assertEquals(1, File(context.filesDir, "garage/test-a/documents").list()?.size)
        garage.addDocument("test-b", sourceUri)
        assertEquals(1, garage.observeDocuments("test-b").first().size)
    }

    @Test fun conversationsAreLimitedOverAllCars() = runBlocking {
        conversationLimit = 2
        for (id in listOf("test-a", "test-b")) garage.saveCar(Car(id = id, name = id, createdAt = 0), emptyList(), newPhoto = null)
        val first = garage.startConversation("test-a", "one", useWeb = true)
        garage.startConversation("test-b", "two", useWeb = false)
        assertThrows(ConversationLimitException::class.java) { runBlocking { garage.startConversation("test-a", "three", useWeb = false) } }
        assertTrue(garage.observeConversations("test-a").first().single().useWeb)

        garage.deleteConversation("test-a", first)
        garage.startConversation("test-a", "three", useWeb = false)
        assertEquals(2, garage.observeConversationCount().first())
    }

    @Test fun servicesUpdateTheOdometerAndOutliveTheirDocument() = runBlocking {
        val services = database.service()
        garage.saveCar(Car(id = "test-a", name = "A", odometerKm = 10_000, createdAt = 0), emptyList(), newPhoto = null)
        garage.addDocument("test-a", sourceUri)
        val document = garage.observeDocuments("test-a").first().single()
        services.saveItem(ServiceItem(carId = "test-a", title = "Engine oil", everyKm = 5_000, documentId = document.id, page = 3))
        val item = services.observeServices("test-a").first().single().item
        val today = LocalDate.now()

        services.addRecord("test-a", ServiceRecord(itemId = item.id, doneOn = today.minusYears(1), odometerKm = 8_000, note = ""))
        assertEquals("An older reading does not replace the latest", 10_000, garage.car("test-a")?.odometerKm)
        services.addReading(OdometerReading("test-a", today, 12_000))
        assertEquals(12_000, garage.car("test-a")?.odometerKm)
        services.deleteReading(OdometerReading("test-a", today, 12_000))
        assertEquals(8_000, garage.car("test-a")?.odometerKm)

        val note = garage.addNote("test-a", "Oil change") { it.writeText("%PDF note"); 1 }
        services.setNote(item.id, note.id)
        assertEquals(note, services.observeServices("test-a").first().single().note)
        garage.deleteNote(note)
        assertEquals("The service outlives its note", null, services.observeServices("test-a").first().single().note)

        garage.deleteDocument(document)
        val kept = services.observeServices("test-a").first().single()
        assertEquals(null, kept.document)
        assertEquals(1, kept.records.size)
    }

    @Test fun inspectionsKeepTheirFaults() = runBlocking {
        val services = database.service()
        garage.saveCar(Car(id = "test-a", name = "A", createdAt = 0), emptyList(), newPhoto = null)
        services.addInspection(
            Inspection(carId = "test-a", inspectedOn = LocalDate.now(), odometerKm = 9_000, result = InspectionResult.FAILED, validUntil = null),
            listOf(InspectionFault(inspectionId = 0, description = "Brake hoses", level = FaultLevel.MAJOR)),
        )
        val fault = services.observeInspections("test-a").first().single().faults.single()
        services.setFixed(fault.id, true)
        assertTrue(services.observeInspections("test-a").first().single().faults.single().fixed)
        assertEquals(9_000, garage.car("test-a")?.odometerKm)
    }
}
