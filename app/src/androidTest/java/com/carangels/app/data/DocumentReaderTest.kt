package com.carangels.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Reads a small manual with a printed page and a scanned page, then searches it. */
@RunWith(AndroidJUnit4::class)
class DocumentReaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).build()
    private val files = GarageFiles(context)
    private val garage = GarageRepository(database.dao(), files, carLimit = { 2 }, documentLimit = { 50 }, conversationLimit = { 5 })
    private val scope = CoroutineScope(Job())
    private val source = File(context.filesDir, "garage/reader-test.pdf")

    @After fun cleanUp() = runBlocking {
        scope.cancel()
        garage.deleteCar("reader-a")
        garage.deleteCar("reader-b")
        source.delete()
        database.close()
    }

    @Test fun printedAndScannedPagesAreFoundForTheRightCarOnly() = runBlocking {
        writeManual()
        for (id in listOf("reader-a", "reader-b")) garage.saveCar(Car(id = id, name = id, createdAt = 0), emptyList(), null)
        garage.addDocument("reader-a", FileProvider.getUriForFile(context, "${context.packageName}.files", source))

        DocumentReader(context, database.dao(), files, PagePictures(files)).start(scope)
        val document = withTimeout(60_000) {
            garage.observeDocuments("reader-a").first { it.single().readState != ReadState.WAITING }.single()
        }
        assertEquals(ReadState.READY, document.readState)
        assertEquals(2, document.pagesRead)

        assertEquals(1, garage.findPages("reader-a", "How do I bleed the brakes?").first().page.number)
        // Page 2 is only a picture of text, asked for in French.
        val scanned = garage.findPages("reader-a", "Schéma du carburateur").first().page
        assertEquals(2, scanned.number)
        assertTrue(scanned.hasPicture)
        // Every bolt keeps its own torque, although OCR reads the two columns apart.
        assertTrue(scanned.text, "Wheel nuts 130 Nm" in scanned.text && "Hose union 14 Nm" in scanned.text)
        assertTrue(garage.findPages("reader-b", "How do I bleed the brakes?").isEmpty())
    }

    private fun writeManual() {
        val pdf = PdfDocument()
        val ink = Paint().apply { textSize = 18f }
        pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create()).let {
            it.canvas.drawText("Bleeding the brakes: open the nipple on the rear caliper first.", 40f, 80f, ink)
            pdf.finishPage(it)
        }
        val scan = Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888)
        Canvas(scan).apply {
            drawColor(Color.WHITE)
            drawText("CARBURETTOR EXPLODED VIEW", 100f, 200f, Paint().apply { textSize = 60f })
            val table = Paint().apply { textSize = 34f }
            listOf("Caliper bolts" to "70 Nm", "Wheel nuts" to "130 Nm", "Hose union" to "14 Nm", "Bleed nipple" to "5 Nm").forEachIndexed { row, (name, torque) ->
                drawText(name, 100f, 900f + row * 60, table)
                drawText(torque, 700f, 900f + row * 60, table)
            }
        }
        pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 2).create()).let {
            it.canvas.drawBitmap(scan, null, android.graphics.Rect(0, 0, 595, 842), null)
            pdf.finishPage(it)
        }
        source.parentFile?.mkdirs()
        source.outputStream().use(pdf::writeTo)
        pdf.close()
    }
}
