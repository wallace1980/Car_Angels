package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    private fun note(steps: List<String>, pictures: Int = 0) = NoteContent(
        title = "Front brake pad replacement",
        facts = listOf("Scarlett · 1967 Jaguar E-Type", "25 December 2026"),
        sections = listOf(
            NoteContent.Section("Summary", listOf("The pads are worn and need to be replaced."), NoteContent.Style.TEXT),
            NoteContent.Section("Steps", steps, NoteContent.Style.NUMBERS),
            NoteContent.Section("Sources", listOf("Workshop manual, page 12"), NoteContent.Style.BULLETS, fixed = true),
        ),
        pictures = List(pictures) { NoteContent.Picture("Page $it", Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }) },
        warning = "Check every figure.",
        pageNumber = { page, pages -> "Page $page of $pages" },
        shortened = "This note was shortened.",
    )

    /** Writes the note and reads it back with another library. */
    private fun print(note: NoteContent): Pair<Int, String> {
        val pages = NotePdf.write(note, file)
        PDFBoxResourceLoader.init(context)
        return PDDocument.load(file).use {
            assertEquals(pages, it.numberOfPages)
            pages to PDFTextStripper().getText(it).replace(Regex("\\s+"), " ")
        }
    }

    @Test fun aShortNoteIsOnePageWithItsPictures() {
        val (pages, text) = print(note(List(5) { "Step number $it with a little text." }, pictures = 2))
        assertEquals(1, pages)
        for (part in listOf("Front brake pad replacement", "Step number 4", "Workshop manual, page 12", "Page 1 of 1", "Check every figure.", "Page 1 ")) assertTrue(part, part in text)
        assertFalse("shortened" in text)
    }

    @Test fun aLongNoteUsesTwoPagesAndLosesNothing() {
        val (pages, text) = print(note(List(45) { "Step number $it. " + "Turn the bolt slowly and look at the pad. ".repeat(3) }))
        assertEquals(2, pages)
        for (step in 0 until 45) assertTrue("step $step", "Step number $step." in text)
    }

    @Test fun anEndlessNoteIsCutToTwoPagesAndSaysSo() {
        for (steps in listOf(List(400) { "Step number $it. " + "Turn the bolt slowly. ".repeat(6) }, listOf("Turn the bolt slowly. ".repeat(3_000)))) {
            val (pages, text) = print(note(steps, pictures = 2))
            assertEquals(2, pages)
            assertTrue("This note was shortened." in text)
            assertTrue("The sources always stay", "Workshop manual, page 12" in text)
        }
    }
}
