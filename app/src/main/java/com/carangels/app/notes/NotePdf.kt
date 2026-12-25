package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.text.LineBreaker
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File

/** What a note prints. All texts are already in the owner's language. */
class NoteContent(
    val title: String,
    /** The car, the date and the odometer, one line each. */
    val facts: List<String>,
    val sections: List<Section>,
    /** Pages of the car's documents that the conversation cited. Left out when there is no room. */
    val pictures: List<Picture>,
    /** Printed at the bottom of every page. */
    val warning: String,
    val pageNumber: (page: Int, pages: Int) -> String,
    /** Added when the text had to be cut to fit. */
    val shortened: String,
) {
    enum class Style { TEXT, BULLETS, NUMBERS }

    /** @param fixed never cut, for the sources and the figures to check */
    class Section(val heading: String, val lines: List<String>, val style: Style, val fixed: Boolean = false)
    class Picture(val caption: String, val bitmap: Bitmap)
}

/**
 * Prints a note on one or two A4 pages. When the text is too long the letters get smaller first, and then the last lines
 * of the longest section are left out. Sizes are in points, the unit of a PDF.
 */
object NotePdf {
    const val MAX_PAGES = 2
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 48
    private const val BOTTOM = HEIGHT - 64
    private const val INNER = WIDTH - 2 * MARGIN
    private const val INDENT = 18
    private const val PICTURE_GAP = 16
    private const val MIN_PICTURE_HEIGHT = 170
    private const val MAX_PICTURE_HEIGHT = 330
    private const val MAX_SINGLE_HEIGHT = 480
    private val TEXT_SIZES = listOf(11f, 10.5f, 10f, 9.5f, 9f)

    // The same colours as the ID card, which is a printed object too.
    private val INK = Color.rgb(0x1D, 0x21, 0x1E)
    private val FADED = Color.rgb(0x5A, 0x5F, 0x57)
    private val GREEN = Color.rgb(0x1F, 0x4D, 0x3A)
    private val BRASS = Color.rgb(0xD9, 0xB4, 0x5B)

    /** @return the number of pages */
    fun write(note: NoteContent, target: File): Int {
        val print = arrange(note)
        placePictures(print, note.pictures)
        val pdf = PdfDocument()
        try {
            for (number in 1..print.pages) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
                print.items.filter { it.page == number }.forEach { it.draw(page.canvas) }
                drawFooter(page.canvas, note, number, print.pages)
                pdf.finishPage(page)
            }
            target.outputStream().use(pdf::writeTo)
        } finally {
            pdf.close()
        }
        return print.pages
    }

    private fun arrange(note: NoteContent): Print {
        for (size in TEXT_SIZES) Print(size).apply { addText(note, note.sections) }.takeIf { it.pages <= MAX_PAGES }?.let { return it }

        var sections = note.sections
        while (true) {
            val longest = sections.filter { !it.fixed && it.lines.isNotEmpty() }.maxByOrNull { section -> section.lines.sumOf { it.length } }
            // One endless line is cut in half, a list loses its last line.
            sections = sections.map {
                when {
                    it !== longest -> it
                    it.lines.size > 1 -> NoteContent.Section(it.heading, it.lines.dropLast(1), it.style)
                    it.lines.single().length > 40 -> NoteContent.Section(it.heading, listOf(it.lines.single().let { line -> line.take(line.length / 2) + "…" }), it.style)
                    else -> NoteContent.Section(it.heading, emptyList(), it.style)
                }
            }
            val print = Print(TEXT_SIZES.last()).apply {
                addText(note, sections + NoteContent.Section("", listOf(note.shortened), NoteContent.Style.TEXT, fixed = true))
            }
            if (print.pages <= MAX_PAGES || longest == null) return print
        }
    }

    /** One large picture or two side by side below the text, if a readable size fits. */
    private fun placePictures(print: Print, all: List<NoteContent.Picture>) {
        val pictures = all.take(2)
        if (pictures.isEmpty()) return
        if (print.room < MIN_PICTURE_HEIGHT + 40 && print.pages < MAX_PAGES) print.newPage()
        val height = minOf(print.room - 40, if (pictures.size == 1) MAX_SINGLE_HEIGHT else MAX_PICTURE_HEIGHT)
        if (height < MIN_PICTURE_HEIGHT) return
        val width = if (pictures.size == 1) INNER else (INNER - PICTURE_GAP) / 2
        val top = print.y + 14
        pictures.forEachIndexed { index, picture ->
            val left = MARGIN + index * (width + PICTURE_GAP)
            val scale = minOf(width.toFloat() / picture.bitmap.width, height.toFloat() / picture.bitmap.height)
            val frame = RectF(0f, 0f, picture.bitmap.width * scale, picture.bitmap.height * scale).apply { offset(left.toFloat(), top.toFloat()) }
            print.items += Print.Item(print.pages) { canvas ->
                canvas.drawBitmap(picture.bitmap, null, frame, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(frame, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.5f; color = FADED })
            }
            val caption = layout(picture.caption, paint(8f, FADED), width, maxLines = 2)
            print.items += Print.Item(print.pages, left, frame.bottom.toInt() + 4, caption)
        }
    }

    private fun drawFooter(canvas: Canvas, note: NoteContent, page: Int, pages: Int) {
        canvas.drawLine(MARGIN.toFloat(), HEIGHT - 52f, WIDTH - MARGIN.toFloat(), HEIGHT - 52f, Paint().apply { color = BRASS; strokeWidth = 1f })
        val number = note.pageNumber(page, pages)
        val small = paint(8f, FADED)
        val numberWidth = small.measureText(number)
        canvas.drawText(number, WIDTH - MARGIN - numberWidth, HEIGHT - 36f, small)
        canvas.at(MARGIN, HEIGHT - 46) { layout(note.warning, small, INNER - numberWidth.toInt() - 20, maxLines = 2).draw(this) }
    }

    /** Collects what goes on each page before anything is drawn, so different sizes can be tried. */
    private class Print(private val size: Float) {
        class Item(val page: Int, val draw: (Canvas) -> Unit) {
            constructor(page: Int, x: Int, y: Int, text: StaticLayout) : this(page, { canvas -> canvas.at(x, y) { text.draw(this) } })
        }

        val items = mutableListOf<Item>()
        var pages = 1
            private set
        var y = MARGIN
            private set
        val room get() = BOTTOM - y

        fun newPage() {
            pages++
            y = MARGIN
        }

        fun addText(note: NoteContent, sections: List<NoteContent.Section>) {
            add(note.title, paint(20f, GREEN, Typeface.create(Typeface.SERIF, Typeface.BOLD)))
            y += 4
            note.facts.forEach { add(it, paint(9.5f, FADED)) }
            y += 6
            val line = y.toFloat()
            items += Item(pages) { canvas ->
                canvas.drawLine(MARGIN.toFloat(), line, WIDTH - MARGIN.toFloat(), line, Paint().apply { color = BRASS; strokeWidth = 1.5f })
            }
            y += 4
            for (section in sections.filter { it.lines.isNotEmpty() }) {
                y += (size * 0.9f).toInt()
                if (section.heading.isNotEmpty()) {
                    // A heading never stays alone at the bottom of a page.
                    if (room < size * 5) newPage()
                    add(section.heading, paint(size + 2, GREEN, Typeface.create(Typeface.SERIF, Typeface.BOLD)))
                    y += 3
                }
                section.lines.forEachIndexed { index, text ->
                    val mark = when (section.style) {
                        NoteContent.Style.TEXT -> null
                        NoteContent.Style.BULLETS -> "•"
                        NoteContent.Style.NUMBERS -> "${index + 1}."
                    }
                    add(text, paint(size, INK), mark)
                    y += (size * 0.3f).toInt()
                }
            }
        }

        /** Adds a paragraph, continued on the next page when needed. */
        private fun add(text: String, paint: TextPaint, mark: String? = null) {
            val left = if (mark == null) MARGIN else MARGIN + INDENT
            val width = WIDTH - MARGIN - left
            var rest = text
            var first = true
            while (rest.isNotEmpty()) {
                val all = layout(rest, paint, width)
                val fitting = (0 until all.lineCount).count { all.getLineBottom(it) <= room }
                if (fitting == 0) {
                    newPage()
                    continue
                }
                val end = all.getLineEnd(fitting - 1)
                val part = if (fitting == all.lineCount) all else layout(rest.take(end), paint, width)
                if (first && mark != null) items += Item(pages, MARGIN, y, layout(mark, paint, INDENT))
                items += Item(pages, left, y, part)
                y += part.height
                rest = rest.drop(end)
                first = false
                if (rest.isNotEmpty()) newPage()
            }
        }
    }

    private fun paint(size: Float, color: Int, typeface: Typeface = Typeface.SANS_SERIF) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = typeface
        }

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int = Int.MAX_VALUE): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, 1.12f)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .setMaxLines(maxLines)
            .setEllipsize(if (maxLines == Int.MAX_VALUE) null else android.text.TextUtils.TruncateAt.END)
            .build()

    private fun Canvas.at(x: Int, y: Int, draw: Canvas.() -> Unit) {
        save()
        translate(x.toFloat(), y.toFloat())
        draw()
        restore()
    }
}
