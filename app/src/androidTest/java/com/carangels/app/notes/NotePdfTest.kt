package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carangels.app.R
import com.carangels.app.guide.Schematic
import com.carangels.app.guide.SchematicWords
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

/** A note is one or two pages when that is enough, and at most four, whatever the assistant writes. */
@RunWith(AndroidJUnit4::class)
class NotePdfTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "note-test.pdf")

    @After fun cleanUp() {
        file.delete()
    }

    private val icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    private fun note(steps: List<NoteStep>, pictures: Int = 0, others: List<NoteRow> = emptyList(), sketches: List<Sketch> = emptyList(), checks: List<String> = emptyList(), notices: List<String> = emptyList(), drawings: Map<Int, NoteContent.Drawing> = emptyMap()) = NoteContent(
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
        sketches = sketches,
        remarks = listOf(NoteContent.Remark("Sources", listOf("Workshop manual, page 12"))),
        words = NoteContent.Words(
            "Goal", "Steps", "Parts and fluids", "Tools", "Torques in the manual", "Other torques", "Safety", "Final checks",
            warning = "Check every figure.", pageNumber = { page, pages -> "Page $page of $pages" }, shortened = "This note was shortened.",
        ),
        sketchWords = SketchWords("Tightening torques", "Tighten crosswise", "Tyre pressures", "Gaps", "Quantities", "Front", "Rear", "Drawn by the app"),
        icon = { icon },
        warningIcon = icon,
        titleFont = context.resources.getFont(R.font.jost),
        checks = checks,
        notices = notices,
        drawings = drawings,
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

    @Test fun everyPrincipleDrawingIsPrintedWithItsLegend() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        fun asset(name: String) = app.assets.open("schematics/$name").bufferedReader().use { it.readText() }
        val words = SchematicWords.read(asset("fr.txt"))
        val drawer = SchematicDrawer()
        for (part in Schematic.read(asset("drawings.txt")).values.chunked(4)) {
            val drawings = part.mapIndexed { index, it ->
                val said = words.getValue(it.key)
                index to NoteContent.Drawing(said.title, it.height / Schematic.WIDTH, said.legend, said.notes) { canvas, x, y, width -> drawer.draw(canvas, it, x, y, width) }
            }.toMap()
            val (_, text) = print(note(steps(4), notices = listOf("Look up the torque first."), drawings = drawings))
            assertTrue("Look up the torque first." in text)
            for (drawing in drawings.values) for (line in drawing.legend.map { it.second } + drawing.notes + drawing.title) assertTrue(line, line.replace(Regex("\\s+"), " ") in text)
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

    @Test fun drawingsAreMadeFromTheValues() {
        val sketches = listOf(
            Sketch.WheelNuts(listOf(0, 2, 4, 1, 3), "95 Nm"),
            Sketch.Torques(listOf(NoteRow("Caliper bolts", "50 Nm"), NoteRow("Wheel nuts", "95 Nm"))),
            Sketch.TyrePressures("2.1 bar", "2.3 bar"),
            Sketch.Gaps(listOf(NoteRow("Spark plug gap", "0.6 mm"))),
            Sketch.Fluids(listOf(NoteRow("Engine oil", "8.5 l"), NoteRow("Coolant", "18 l"))),
        )
        val (pages, text) = print(note(steps(6), pictures = 1, sketches = sketches))
        assertTrue(pages <= 2)
        for (part in listOf("Tighten crosswise", "2.1 bar", "Rear", "0.6 mm", "Coolant", "Drawn by the app")) assertTrue(part, part in text)
        assertFalse("The table of torques already has bars", "Tightening torques" in text)
    }

    @Test fun aLongNoteUsesTwoPagesAndLosesNoStep() {
        val (pages, text) = print(note(steps(18, details = 1), pictures = 4))
        assertEquals(2, pages)
        for (step in 0 until 18) assertTrue("step $step", "Step number $step " in text)
        for (picture in 0 until 4) assertTrue("picture $picture", "Workshop manual, page $picture" in text)
        assertFalse("shortened" in text)
    }

    @Test fun aDetailedJobGetsMorePagesInsteadOfLosingSteps() {
        val sentence = "Hold the filter with the second spanner so that the pipe does not twist, and let the rest of the fuel run into the tray."
        val (pages, text) = print(note(List(14) { NoteStep("Step number $it with a little text.", List(5) { sentence }) }, pictures = 3, checks = listOf("Everything is dry.", "It starts at once.")))
        assertTrue("$pages", pages in 3..4)
        for (step in 0 until 14) assertTrue("step $step", "Step number $step " in text)
        assertTrue(text, text.indexOf("Step number 13") < text.indexOf("Final checks") && "It starts at once." in text)
        assertFalse("shortened" in text)
    }

    @Test fun anEndlessNoteIsCutAndSaysSo() {
        for (steps in listOf(steps(400, details = 3), listOf(NoteStep("Turn the bolt slowly. ".repeat(3_000), emptyList())))) {
            val (pages, text) = print(note(steps, pictures = 2))
            assertTrue(pages <= NotePdf.MAX_PAGES)
            assertTrue("This note was shortened." in text)
            assertTrue("The sources always stay", "Workshop manual, page 12" in text)
        }
    }
}
