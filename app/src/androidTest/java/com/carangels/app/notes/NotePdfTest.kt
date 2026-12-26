package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carangels.app.R
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A note is at most two pages, whatever the assistant writes. */
@RunWith(AndroidJUnit4::class)
class NotePdfTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "note-test.pdf")

    @After fun cleanUp() {
        file.delete()
    }

    private val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private fun note(steps: List<NoteStep>, pictures: Int = 0, others: List<NoteRow> = emptyList()) = NoteContent(
        title = "Front brake pad replacement",
        facts = listOf("Scarlett · 1967 Jaguar E-Type", "25 December 2026"),
        photo = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) },
        goal = "Replace the worn pads.",
        steps = steps,
        parts = listOf(NoteRow("Brake pads", "4"), NoteRow("Brake fluid", "DOT 4")),
        tools = listOf("17 mm socket", "Jack"),
        manualValues = listOf(NoteRow("Caliper bolts", "50 Nm"), NoteRow("Wheel nuts", "95 Nm")),
        values = others,
        safety = listOf("Support the car on stands."),
        figures = List(pictures) { NoteContent.Figure("Workshop manual, page $it", Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }) },
        remarks = listOf(NoteContent.Remark("Sources", listOf("Workshop manual, page 12"))),
        words = NoteContent.Words(
            "Goal", "Steps", "Parts and fluids", "Tools", "Torques in the manual", "Other torques", "Safety",
            warning = "Check every figure.", pageNumber = { page, pages -> "Page $page of $pages" }, shortened = "This note was shortened.",
        ),
        icon = { icon },
        warningIcon = icon,
        titleFont = context.resources.getFont(R.font.jost),
    )

    private fun steps(count: Int, details: Int = 0) = List(count) { step -> NoteStep("Step number $step with a little text.", List(details) { "Detail $it of the work." }) }

    /** Writes the note and reads it back with another library. */
    private fun print(note: NoteContent): Pair<Int, String> {
        val pages = NotePdf.write(note, file)
        PDFBoxResourceLoader.init(context)
        return PDDocument.load(file).use {
            assertEquals(pages, it.numberOfPages)
            pages to PDFTextStripper().getText(it).replace(Regex("\\s+"), " ")
        }
    }

    @Test fun aShortNoteIsOnePageWithTablesAndPictures() {
        val (pages, text) = print(note(steps(5), pictures = 2))
        assertEquals(1, pages)
        val expected = listOf(
            "Front brake pad replacement", "Replace the worn pads.", "Brake fluid", "DOT 4", "17 mm socket", "Caliper bolts", "50 Nm", "Support the car on stands.",
            "Step number 4", "Workshop manual, page 0", "Workshop manual, page 1", "Workshop manual, page 12", "Page 1 of 1", "Check every figure.",
        )
        for (part in expected) assertTrue(part, part in text)
        assertFalse("shortened" in text)
    }

    @Test fun valuesOfTheManualAndOfTheAssistantStayApart() {
        val (_, text) = print(note(steps(3), others = listOf(NoteRow("Bleed screw", "9 Nm", "Not in the manual"))))
        assertTrue(text, text.indexOf("Torques in the manual") < text.indexOf("Wheel nuts") && text.indexOf("Wheel nuts") < text.indexOf("Other torques"))
        assertTrue(text, text.indexOf("Other torques") < text.indexOf("Bleed screw") && "Not in the manual" in text)
        assertFalse("No empty table", "Other torques" in print(note(steps(3))).second)
    }

    @Test fun aLongNoteUsesTwoPagesAndLosesNoStep() {
        val (pages, text) = print(note(steps(18, details = 1), pictures = 4))
        assertEquals(2, pages)
        for (step in 0 until 18) assertTrue("step $step", "Step number $step " in text)
        for (picture in 0 until 4) assertTrue("picture $picture", "Workshop manual, page $picture" in text)
        assertFalse("shortened" in text)
    }

    @Test fun anEndlessNoteIsCutToTwoPagesAndSaysSo() {
        for (steps in listOf(steps(400, details = 3), listOf(NoteStep("Turn the bolt slowly. ".repeat(3_000), emptyList())))) {
            val (pages, text) = print(note(steps, pictures = 2))
            assertTrue(pages <= 2)
            assertTrue("This note was shortened." in text)
            assertTrue("The sources always stay", "Workshop manual, page 12" in text)
        }
    }
}
