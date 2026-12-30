package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.compose.ui.graphics.toArgb
import com.carangels.app.ui.theme.Accent
import java.io.File

/** What a note prints. All texts are already in the owner's language. */
class NoteContent(
    val title: String,
    /** The car, the date and the odometer, one line each. */
    val facts: List<String>,
    val photo: Bitmap?,
    val goal: String,
    val steps: List<NoteStep>,
    val parts: List<NoteRow>,
    val tools: List<String>,
    /** Copied from the pages of the manual. */
    val manualValues: List<NoteRow>,
    /** What the assistant wrote and [manualValues] does not have. */
    val values: List<NoteRow>,
    val safety: List<String>,
    /** Drawings from the car's documents that the conversation cited. */
    val figures: List<Figure>,
    /** Charts and drawings the app makes from the values above. */
    val sketches: List<Sketch>,
    val sketchWords: SketchWords,
    /** Sources and warnings. Never left out. */
    val remarks: List<Remark>,
    val words: Words,
    val icon: (StepAction) -> Bitmap,
    val warningIcon: Bitmap,
    val titleFont: Typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD),
    /** What to look at after the work, to tick off. */
    val checks: List<String> = emptyList(),
    /** What to know about this car before the work begins. */
    val notices: List<String> = emptyList(),
    /** Values the work needs and no source has. */
    val missing: List<NoteRow> = emptyList(),
    /** Principle drawings, by the number of the step from 0. */
    val drawings: Map<Int, Drawing> = emptyMap(),
) {
    /** @param ratio its height for a width of one */
    class Drawing(val title: String, val ratio: Float, val legend: List<Pair<String, String>>, val notes: List<String>, val draw: (Canvas, x: Float, y: Float, width: Float) -> Unit)

    class Figure(val caption: String, val bitmap: Bitmap)
    class Remark(val heading: String, val lines: List<String>)

    data class Words(
        val goal: String, val steps: String, val parts: String, val tools: String, val manualValues: String, val values: String, val safety: String, val checks: String,
        /** Printed at the bottom of every page. */
        val warning: String,
        val pageNumber: (page: Int, pages: Int) -> String,
        /** Added when something had to be left out to fit. */
        val shortened: String,
        val notices: String = "",
        val missing: String = "",
    )
}

/**
 * Prints a note on A4 pages, as a job card: what is needed first, then the steps with drawings beside them. One or two
 * pages are the aim. A job with many detailed steps gets up to [MAX_PAGES], because a step that is missing can break an
 * engine. Only beyond that the drawings go, and then the last steps. Sizes are in points, the unit of a PDF.
 */
object NotePdf {
    const val MAX_PAGES = 6
    private const val USUAL_PAGES = 2
    private const val WIDTH = 595f
    private const val HEIGHT = 842f
    private const val MARGIN = 36f
    private const val BOTTOM = HEIGHT - 56f
    private const val INNER = WIDTH - 2 * MARGIN
    private const val GAP = 12f
    private const val HEADER = 104f
    private const val FIGURE_WIDTH = 196f
    private const val FIGURE_HEIGHT = 250f
    private const val MIN_FIGURE_ROOM = 150f
    private const val MAX_ROWS = 12
    private const val MAX_STEP = 600
    private const val MAX_DETAILS = 8

    /** Around what the manual of this car says about a step. */
    private const val OWN_PAD = 4f
    private val SCALES = listOf(1f, 0.94f, 0.88f, 0.82f)

    private val INK = Color.rgb(0x1E, 0x24, 0x28)
    private val FADED = Color.rgb(0x52, 0x5D, 0x66)
    private val LINE = Color.rgb(0xD5, 0xDC, 0xE1)
    private val ROW = Color.rgb(0xF4, 0xF6, 0xF8)

    /** @return the number of pages */
    fun write(note: NoteContent, target: File): Int {
        val print = arrange(note)
        val pdf = PdfDocument()
        try {
            print.pages.forEachIndexed { index, items ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH.toInt(), HEIGHT.toInt(), index + 1).create())
                items.forEach { it(page.canvas) }
                drawFooter(page.canvas, note, index + 1, print.pages.size)
                pdf.finishPage(page)
            }
            target.outputStream().use(pdf::writeTo)
        } finally {
            pdf.close()
        }
        return print.pages.size
    }

    private fun arrange(note: NoteContent): Print {
        // One endless step would never fit, so its end is cut before anything is placed.
        val steps = note.steps.map { step ->
            NoteStep(step.text.cut(MAX_STEP), step.details.take(MAX_DETAILS).map { it.cut(MAX_STEP) }, step.own?.cut(MAX_STEP))
        }
        val cut = steps != note.steps || listOf(note.parts, note.values, note.tools, note.safety, note.checks).any { it.size > MAX_ROWS }
        // A page and a few lines are better on one page, as long as the letters stay easy to read.
        for (scale in SCALES.take(3)) Print(note, scale, steps, note.figures, cut).takeIf { it.pages.size == 1 }?.let { return it }
        for (pages in USUAL_PAGES..MAX_PAGES) for (scale in SCALES.take(3)) {
            Print(note, scale, steps, note.figures, cut).takeIf { it.pages.size <= pages }?.let { return it }
        }
        for (figures in listOf(note.figures, emptyList()).distinct()) for (scale in SCALES) {
            Print(note, scale, steps, figures, cut).takeIf { it.pages.size <= MAX_PAGES }?.let { return it }
        }
        // The largest number of steps that fits.
        var fits = 0
        var tooMany = steps.size
        while (tooMany - fits > 1) {
            val middle = (fits + tooMany) / 2
            if (Print(note, SCALES.last(), steps.take(middle), emptyList(), true).pages.size <= MAX_PAGES) fits = middle else tooMany = middle
        }
        return Print(note, SCALES.last(), steps.take(fits), emptyList(), true)
    }

    private fun String.cut(limit: Int) = if (length <= limit) this else take(limit - 1).trimEnd() + "…"

    private fun drawFooter(canvas: Canvas, note: NoteContent, page: Int, pages: Int) {
        canvas.drawLine(MARGIN, HEIGHT - 46, WIDTH - MARGIN, HEIGHT - 46, Paint().apply { color = LINE; strokeWidth = 1f })
        val number = note.words.pageNumber(page, pages)
        val small = paint(7.5f, FADED)
        val numberWidth = small.measureText(number)
        canvas.drawText(number, WIDTH - MARGIN - numberWidth, HEIGHT - 32, small)
        canvas.at(MARGIN, HEIGHT - 40) { layout(note.words.warning, small, INNER - numberWidth - 20, maxLines = 2).draw(this) }
    }

    /** Something with a known height. */
    private class Block(val height: Float, val draw: (Canvas, x: Float, y: Float) -> Unit)

    /** Decides what goes where. Nothing is drawn yet, so several sizes can be tried. */
    private class Print(private val note: NoteContent, private val scale: Float, steps: List<NoteStep>, figures: List<NoteContent.Figure>, shortened: Boolean) {
        val pages = mutableListOf(mutableListOf<(Canvas) -> Unit>())
        private var y = 0f

        init {
            header()
            if (note.goal.isNotEmpty()) place(goal())
            needed()
            if (note.manualValues.isNotEmpty()) place(values(note.words.manualValues, note.manualValues.take(MAX_ROWS)))
            if (note.values.isNotEmpty()) place(values(note.words.values, note.values.take(MAX_ROWS)))
            if (note.missing.isNotEmpty()) place(values(note.words.missing, note.missing))
            sketches(note.sketches)
            if (note.notices.isNotEmpty()) place(warning(note.words.notices, note.notices.take(MAX_ROWS), Accent.BUTTER))
            if (note.safety.isNotEmpty()) place(warning(note.words.safety, note.safety.take(MAX_ROWS), Accent.ROSE))
            if (steps.isNotEmpty()) procedure(steps, figures) else pictures(figures.map(::figure))
            if (note.checks.isNotEmpty()) place(table(note.words.checks, note.checks.take(MAX_ROWS).map { NoteRow(it, "") }, INNER, Accent.SAGE, tick = true))
            if (shortened) place(remark(NoteContent.Remark("", listOf(note.words.shortened))))
            note.remarks.forEach { place(remark(it)) }
        }

        private fun newPage() {
            pages += mutableListOf<(Canvas) -> Unit>()
            y = MARGIN
        }

        private fun add(block: Block, x: Float, top: Float) {
            pages.last() += { canvas -> block.draw(canvas, x, top) }
        }

        private fun place(block: Block) {
            if (y + block.height > BOTTOM && y > MARGIN) newPage()
            add(block, MARGIN, y)
            y += block.height + GAP * scale
        }

        private fun header() {
            val accent = Accent.SAGE.print
            val photo = note.photo
            val textWidth = if (photo == null) INNER else INNER - 150
            val facts = layout(note.facts.joinToString("\n"), paint(9f, accent.ink.toArgb()), textWidth, maxLines = 4)
            // A long title gets smaller letters, so it does not touch the edge of the page.
            val titles = listOf(21f, 17f, 14f).map { size -> layout(note.title, heading(size, accent.ink.toArgb(), note.titleFont), textWidth, maxLines = 2) }
            val title = titles.firstOrNull { it.height + facts.height + 6 <= HEADER - 20 } ?: titles.last()
            val top = (HEADER - title.height - facts.height - 6) / 2
            pages.last() += { canvas ->
                canvas.drawRect(0f, 0f, WIDTH, HEADER, fill(accent.container.toArgb()))
                canvas.drawRect(0f, HEADER, WIDTH, HEADER + 3, fill(accent.strong.toArgb()))
                canvas.at(MARGIN, top) { title.draw(this) }
                canvas.at(MARGIN, top + title.height + 6) { facts.draw(this) }
                photo?.let { canvas.drawCropped(it, RectF(WIDTH - MARGIN - 132, 12f, WIDTH - MARGIN, HEADER - 12), 10f) }
            }
            y = HEADER + 3 + GAP
        }

        private fun goal(): Block {
            val accent = Accent.SKY.print
            val pad = 10f * scale
            val label = note.words.goal.takeIf { it.isNotEmpty() }?.let { layout(it, bold(10.5f * scale, accent.ink.toArgb()), 90f) }
            val indent = if (label == null) pad else 90 + 2 * pad
            val text = layout(note.goal, paint(10.5f * scale, accent.ink.toArgb()), INNER - indent - pad, maxLines = 4)
            val height = maxOf(label?.height ?: 0, text.height) + 2 * pad
            return Block(height) { canvas, x, top ->
                canvas.box(x, top, INNER, height, accent.container.toArgb())
                label?.let { canvas.at(x + pad, top + pad) { it.draw(this) } }
                canvas.at(x + indent, top + pad) { text.draw(this) }
            }
        }

        /** The parts and the tools, side by side when there are both. */
        private fun needed() {
            val parts = note.parts.take(MAX_ROWS)
            val tools = note.tools.take(MAX_ROWS).map { NoteRow(it, "") }
            val both = parts.isNotEmpty() && tools.isNotEmpty()
            val left = if (both) (INNER - GAP) * 0.6f else INNER
            val right = if (both) INNER - GAP - left else INNER
            val blocks = listOfNotNull(
                parts.takeIf { it.isNotEmpty() }?.let { table(note.words.parts, it, left, Accent.PEACH) },
                tools.takeIf { it.isNotEmpty() }?.let { table(note.words.tools, it, right, Accent.LAVENDER, tick = true) },
            )
            if (blocks.isEmpty()) return
            val height = blocks.maxOf { it.height }
            if (y + height > BOTTOM && y > MARGIN) newPage()
            blocks.forEachIndexed { index, block -> add(block, if (index == 0) MARGIN else MARGIN + left + GAP, y) }
            y += height + GAP * scale
        }

        /** Two in a row, each half as wide as the page. */
        private fun sketches(sketches: List<Sketch>) {
            val accent = Accent.SKY.print
            val colors = SketchColors(Color.WHITE, INK, FADED, LINE, accent.container.toArgb(), accent.strong.toArgb())
            val drawer = SketchDrawer(note.sketchWords, colors, 0.95f * scale)
            // The table of the manual's values already compares its torques with bars.
            val shown = sketches.filterNot { it is Sketch.Torques && maxOf(note.manualValues.count { row -> row.torque != null }, note.values.count { row -> row.torque != null }) >= 2 }
            for (pair in shown.chunked(2)) {
                val width = if (pair.size == 2) (INNER - GAP) / 2 else INNER * 0.6f
                val height = pair.maxOf(drawer::height)
                if (y + height > BOTTOM && y > MARGIN) newPage()
                pair.forEachIndexed { index, sketch ->
                    add(Block(height) { canvas, x, top -> drawer.draw(canvas, sketch, x, top, width) }, MARGIN + index * (width + GAP), y)
                }
                y += height + GAP * scale
            }
        }

        private fun values(heading: String, rows: List<NoteRow>): Block = table(heading, rows, INNER, Accent.BUTTER, bars = rows.count { it.torque != null } >= 2)

        /**
         * @param tick draws a box to tick in front of each row
         * @param bars compares the torques in a third column
         */
        private fun table(heading: String, rows: List<NoteRow>, width: Float, accent: Accent, tick: Boolean = false, bars: Boolean = false): Block {
            val colors = accent.print
            val size = 9.5f * scale
            val pad = 5f * scale
            val start = if (tick) 22f else 10f
            val hasValues = rows.any { it.value.isNotEmpty() }
            val barWidth = if (bars) width * 0.3f else 0f
            val names = if (hasValues) (width - barWidth) * 0.55f else width
            val title = layout(heading, bold(size + 1, colors.ink.toArgb()), width - 20)
            val cells = rows.map { row ->
                val value = if (row.value.isEmpty()) null else layout(row.value, bold(size, INK), width - barWidth - names - 10, maxLines = 3)
                layout(row.label(), paint(size, INK), (if (value == null) width - barWidth else names) - start - 6, maxLines = 4) to value
            }
            val heights = cells.map { (name, value) -> maxOf(name.height, value?.height ?: 0) + 2 * pad }
            val head = title.height + 2 * pad
            val height = head + heights.sum()
            val most = rows.mapNotNull { it.torque }.maxOrNull() ?: 1.0
            return Block(height) { canvas, x, top ->
                val shape = RectF(x, top, x + width, top + height)
                canvas.save()
                canvas.clipPath(Path().apply { addRoundRect(shape, 8f, 8f, Path.Direction.CW) })
                canvas.drawRect(x, top, x + width, top + head, fill(colors.container.toArgb()))
                canvas.at(x + 10, top + pad) { title.draw(this) }
                var at = top + head
                cells.forEachIndexed { index, (name, value) ->
                    if (index % 2 == 1) canvas.drawRect(x, at, x + width, at + heights[index], fill(ROW))
                    if (tick) canvas.tickBox(x + 9, at + heights[index] / 2, 8f)
                    canvas.at(x + start, at + pad) { name.draw(this) }
                    value?.let { canvas.at(x + names, at + pad) { it.draw(this) } }
                    rows[index].torque?.takeIf { bars }?.let { torque ->
                        val long = (barWidth - 14) * (torque / most).toFloat()
                        val middle = at + heights[index] / 2
                        canvas.drawRoundRect(x + width - barWidth, middle - 3.5f, x + width - barWidth + long.coerceAtLeast(3f), middle + 3.5f, 2f, 2f, fill(colors.strong.toArgb()))
                    }
                    at += heights[index]
                }
                canvas.restore()
                canvas.drawRoundRect(shape, 8f, 8f, stroke(LINE, 0.8f))
            }
        }

        private fun warning(heading: String, lines: List<String>, tone: Accent): Block {
            val accent = tone.print
            val pad = 10f * scale
            val left = 34f
            val title = layout(heading, bold(10.5f * scale, accent.ink.toArgb()), INNER - left - pad)
            val rows = lines.map { layout(it, paint(9.5f * scale, accent.ink.toArgb()), INNER - left - pad - 10, maxLines = 4) }
            val height = 2 * pad + title.height + rows.sumOf { it.height } + 3f * scale * rows.size
            return Block(height) { canvas, x, top ->
                canvas.box(x, top, INNER, height, accent.container.toArgb())
                canvas.drawBitmap(note.warningIcon, null, RectF(x + 10, top + pad - 1, x + 26, top + pad + 15), smooth(accent.ink.toArgb()))
                canvas.at(x + left, top + pad) { title.draw(this) }
                var at = top + pad + title.height + 3 * scale
                for (row in rows) {
                    canvas.drawCircle(x + left + 2.5f, at + 6 * scale, 1.6f, fill(accent.ink.toArgb()))
                    canvas.at(x + left + 10, at) { row.draw(this) }
                    at += row.height + 3 * scale
                }
            }
        }

        /** The steps, with the drawings in a second column beside them. */
        private fun procedure(steps: List<NoteStep>, figures: List<NoteContent.Figure>) {
            val waiting = ArrayDeque(figures.map(::figure))
            val title = layout(note.words.steps, heading(15f * scale, INK, note.titleFont), INNER)
            // The heading never stays alone at the bottom of a page.
            if (y + title.height + 90 > BOTTOM) newPage()
            add(Block(title.height.toFloat()) { canvas, x, top -> canvas.at(x, top) { title.draw(this) } }, MARGIN, y)
            y += title.height + 6 * scale

            var beside = y
            var width = INNER
            fun fillColumn() {
                beside = y
                val top = y
                while (waiting.isNotEmpty() && beside + waiting.first().height <= BOTTOM) {
                    val block = waiting.removeFirst()
                    add(block, WIDTH - MARGIN - FIGURE_WIDTH, beside)
                    beside += block.height + GAP * scale
                }
                width = if (beside > top) INNER - FIGURE_WIDTH - GAP else INNER
            }
            if (BOTTOM - y > MIN_FIGURE_ROOM) fillColumn()
            steps.forEachIndexed { index, step ->
                // Once the drawings end, the steps use the whole width again.
                if (y >= beside) width = INNER
                var block = card(index + 1, step, width)
                if (y + block.height > BOTTOM) {
                    newPage()
                    fillColumn()
                    block = card(index + 1, step, width)
                }
                add(block, MARGIN, y)
                y += block.height + 5 * scale
            }
            y = maxOf(y, beside) + (GAP - 5) * scale
            pictures(waiting.toList())
        }

        /** Drawings that had no place beside a step, two in a row. */
        private fun pictures(blocks: List<Block>) {
            for (pair in blocks.chunked(2)) {
                val height = pair.maxOf { it.height }
                if (y + height > BOTTOM) newPage()
                pair.forEachIndexed { index, block -> add(block, MARGIN + index * (FIGURE_WIDTH + GAP), y) }
                y += height + GAP * scale
            }
        }

        private fun card(number: Int, step: NoteStep, width: Float): Block {
            val accent = Accent.SAGE.print
            val pad = 7f * scale
            val icon = 24f * scale
            val left = 34f + icon + 8
            val room = width - left - 28
            val text = layout(emphasised(step.text), paint(10.5f * scale, INK), room)
            val details = step.details.map { layout(emphasised(it), paint(9f * scale, FADED), room - 8) }
            val own = step.own?.let { layout(emphasised(it), paint(9.5f * scale, accent.ink.toArgb()), room - 12) }
            val drawing = note.drawings[number - 1]?.let { drawing(it, room) }
            val height = maxOf(icon, text.height + details.sumOf { it.height + 2 }.toFloat() + (if (own == null) 0f else own.height + 2 * OWN_PAD + 4) + if (drawing == null) 0f else drawing.height + 6) + 2 * pad
            return Block(height) { canvas, x, top ->
                canvas.box(x, top, width, height, Color.WHITE, LINE)
                val middle = top + pad + icon / 2
                canvas.drawCircle(x + 18, middle, 10f * scale, fill(accent.strong.toArgb()))
                val digits = bold(10f * scale, Color.WHITE)
                canvas.drawText(number.toString(), x + 18 - digits.measureText(number.toString()) / 2, middle + 3.6f * scale, digits)
                canvas.box(x + 34, top + pad, icon, icon, accent.container.toArgb(), radius = 6f)
                val inside = icon * 0.18f
                canvas.drawBitmap(note.icon(step.action), null, RectF(x + 34 + inside, top + pad + inside, x + 34 + icon - inside, top + pad + icon - inside), smooth(accent.ink.toArgb()))
                var at = if (details.isEmpty() && own == null && drawing == null) top + (height - text.height) / 2 else top + pad
                canvas.at(x + left, at) { text.draw(this) }
                at += text.height + 2
                for (detail in details) {
                    canvas.drawCircle(x + left + 2, at + 5.5f * scale, 1.3f, fill(FADED))
                    canvas.at(x + left + 8, at) { detail.draw(this) }
                    at += detail.height + 2
                }
                own?.let {
                    canvas.box(x + left, at + 2, room, it.height + 2 * OWN_PAD, accent.container.toArgb(), radius = 5f)
                    canvas.at(x + left + 6, at + 2 + OWN_PAD) { it.draw(this) }
                    at += it.height + 2 * OWN_PAD + 4
                }
                drawing?.draw(canvas, x + left, at + 4)
                canvas.tickBox(x + width - 20, top + height / 2, 11f)
            }
        }

        /** A principle drawing with its legend beside it, or below it when there is little room. */
        private fun drawing(drawing: NoteContent.Drawing, room: Float): Block {
            val beside = room >= 300
            val wide = if (beside) room * 0.46f else room
            val words = if (beside) room - wide - 10 else room
            val title = layout(drawing.title, bold(9f * scale, INK), words)
            val number = 13f * scale
            val rows = drawing.legend.map { (key, text) -> key to layout(text, paint(8.5f * scale, INK), words - number - 4) } + drawing.notes.map { "" to layout(it, paint(8.5f * scale, INK), words) }
            val text = title.height + rows.sumOf { it.second.height + 2 } + 3f
            val high = wide * drawing.ratio
            return Block(if (beside) maxOf(high, text) else high + text + 4) { canvas, x, top ->
                drawing.draw(canvas, x, top, wide)
                val left = if (beside) x + wide + 10 else x
                var at = if (beside) top else top + high + 4
                canvas.at(left, at) { title.draw(this) }
                at += title.height + 3
                val digits = bold(7f * scale, Color.WHITE)
                for ((key, line) in rows) {
                    if (key.isNotEmpty()) {
                        val middle = at + 5.5f * scale
                        canvas.drawCircle(left + 5 * scale, middle, 4.8f * scale, fill(INK))
                        canvas.drawText(key, left + 5 * scale - digits.measureText(key) / 2, middle + 2.5f * scale, digits)
                    }
                    canvas.at(if (key.isEmpty()) left else left + number + 4, at) { line.draw(this) }
                    at += line.height + 2
                }
            }
        }

        private fun figure(figure: NoteContent.Figure): Block {
            val room = FIGURE_WIDTH - 12
            val fit = minOf(room / figure.bitmap.width, FIGURE_HEIGHT / figure.bitmap.height)
            val wide = figure.bitmap.width * fit
            val high = figure.bitmap.height * fit
            val caption = layout(figure.caption, paint(8f, FADED), room, maxLines = 2)
            val height = high + caption.height + 16
            return Block(height) { canvas, x, top ->
                canvas.box(x, top, FIGURE_WIDTH, height, Color.WHITE, LINE)
                val from = x + (FIGURE_WIDTH - wide) / 2
                canvas.drawBitmap(figure.bitmap, null, RectF(from, top + 6, from + wide, top + 6 + high), Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.at(x + 6, top + high + 10) { caption.draw(this) }
            }
        }

        private fun remark(remark: NoteContent.Remark): Block {
            val title = if (remark.heading.isEmpty()) null else layout(remark.heading, bold(8.5f, INK), INNER)
            val lines = remark.lines.map { layout(it, paint(8f, FADED), INNER, maxLines = 3) }
            val height = (title?.let { it.height + 3 } ?: 0) + lines.sumOf { it.height + 1 }.toFloat()
            return Block(height) { canvas, x, top ->
                title?.let { canvas.at(x, top) { it.draw(this) } }
                var at = top + (title?.let { it.height + 3 } ?: 0)
                for (line in lines) {
                    canvas.at(x, at) { line.draw(this) }
                    at += line.height + 1
                }
            }
        }
    }

    /** The name with the small print on a line of its own. */
    private fun NoteRow.label(): CharSequence = if (remark.isEmpty()) name else SpannableString("$name\n$remark").apply {
        setSpan(RelativeSizeSpan(0.85f), name.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(FADED), name.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Values stand out, because the owner looks for them with a tool in hand. */
    private fun emphasised(text: String): CharSequence = SpannableString(text).apply {
        NoteText.MEASURE.findAll(text).forEach { setSpan(StyleSpan(Typeface.BOLD), it.range.first, it.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private fun paint(size: Float, color: Int, typeface: Typeface = Typeface.SANS_SERIF) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = typeface
        }

    /** The app's typeface holds all weights in one file, so the weight is a setting. */
    private fun heading(size: Float, color: Int, font: Typeface) = paint(size, color, font).apply { fontVariationSettings = "'wght' 600" }

    private fun bold(size: Float, color: Int) = paint(size, color, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD))

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = width }

    /** For the icons, which are white pictures that take the colour given here. */
    private fun smooth(color: Int) = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }

    private fun layout(text: CharSequence, paint: TextPaint, width: Float, maxLines: Int = Int.MAX_VALUE): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .setMaxLines(maxLines)
            .setEllipsize(if (maxLines == Int.MAX_VALUE) null else TextUtils.TruncateAt.END)
            .build()

    private fun Canvas.box(x: Float, y: Float, width: Float, height: Float, color: Int, border: Int? = null, radius: Float = 8f) {
        drawRoundRect(x, y, x + width, y + height, radius, radius, fill(color))
        border?.let { drawRoundRect(x, y, x + width, y + height, radius, radius, stroke(it, 0.8f)) }
    }

    /** An empty box for a pencil. */
    private fun Canvas.tickBox(x: Float, middle: Float, size: Float) = drawRoundRect(x, middle - size / 2, x + size, middle + size / 2, 2f, 2f, stroke(FADED, 0.9f))

    /** Fills [target] with the middle of the picture. */
    private fun Canvas.drawCropped(picture: Bitmap, target: RectF, radius: Float) {
        val fit = maxOf(target.width() / picture.width, target.height() / picture.height)
        val wide = picture.width * fit
        val high = picture.height * fit
        save()
        clipPath(Path().apply { addRoundRect(target, radius, radius, Path.Direction.CW) })
        drawBitmap(picture, null, RectF(target.centerX() - wide / 2, target.centerY() - high / 2, target.centerX() + wide / 2, target.centerY() + high / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        restore()
    }

    private fun Canvas.at(x: Float, y: Float, draw: Canvas.() -> Unit) {
        save()
        translate(x, y)
        draw()
        restore()
    }
}
