package com.carangels.app.notes

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The words printed in a drawing, in the owner's language. */
class SketchWords(
    val torques: String, val wheelNuts: String, val tyres: String, val gaps: String, val fluids: String,
    val front: String, val rear: String,
    /** Says that the drawing comes from the values in the answer and is not to scale. */
    val origin: String,
)

/** @param soft for areas, [strong] for marks. Text always wears [ink] or [faded]. */
class SketchColors(val paper: Int, val ink: Int, val faded: Int, val line: Int, val soft: Int, val strong: Int)

/**
 * Draws a [Sketch] on any Android canvas, so an answer on the screen and a printed note show the same picture.
 *
 * @param unit one point of the text size, in the units of the canvas
 */
class SketchDrawer(private val words: SketchWords, private val colors: SketchColors, private val unit: Float) {
    private val title = text(11f, colors.ink, bold = true)
    private val label = text(9.5f, colors.ink)
    private val value = text(9.5f, colors.ink, bold = true)
    private val small = text(7.5f, colors.faded)
    private val pad = 10 * unit

    fun title(sketch: Sketch): String = when (sketch) {
        is Sketch.Torques -> words.torques
        is Sketch.WheelNuts -> words.wheelNuts
        is Sketch.TyrePressures -> words.tyres
        is Sketch.Gaps -> words.gaps
        is Sketch.Fluids -> words.fluids
    }

    /** What the drawing says, for owners who cannot see it. */
    fun describe(sketch: Sketch): String = title(sketch) + ": " + when (sketch) {
        is Sketch.Torques -> sketch.rows.joinToString { "${it.name} ${it.value}" }
        is Sketch.WheelNuts -> (sketch.order.indices.map { it + 1 }.joinToString(", ")) + (sketch.torque?.let { ". $it" } ?: "")
        is Sketch.TyrePressures -> "${words.front} ${sketch.front}, ${words.rear} ${sketch.rear}"
        is Sketch.Gaps -> sketch.rows.joinToString { "${it.name} ${it.value}" }
        is Sketch.Fluids -> sketch.rows.joinToString { "${it.name} ${it.value}" }
    }

    fun height(sketch: Sketch): Float = 2 * pad + HEAD * unit + FOOT * unit + when (sketch) {
        is Sketch.Torques -> sketch.rows.size * BAR_ROW * unit
        is Sketch.Fluids -> sketch.rows.size * BAR_ROW * unit
        is Sketch.WheelNuts -> 132 * unit
        is Sketch.TyrePressures -> 132 * unit
        is Sketch.Gaps -> sketch.rows.size * GAP_ROW * unit
    }

    fun draw(canvas: Canvas, sketch: Sketch, x: Float, y: Float, width: Float) {
        val height = height(sketch)
        val frame = RectF(x, y, x + width, y + height)
        canvas.drawRoundRect(frame, 8 * unit, 8 * unit, fill(colors.paper))
        canvas.drawRoundRect(frame, 8 * unit, 8 * unit, line(colors.line, 0.8f))
        canvas.drawText(cut(title(sketch), title, width - 2 * pad), x + pad, y + pad + 9 * unit, title)
        canvas.drawText(cut(words.origin, small, width - 2 * pad), x + pad, y + height - pad, small)
        val area = RectF(x + pad, y + pad + HEAD * unit, x + width - pad, y + height - pad - FOOT * unit)
        when (sketch) {
            is Sketch.Torques -> bars(canvas, area, sketch.rows) { checkNotNull(it.torque) }
            is Sketch.Fluids -> bars(canvas, area, sketch.rows) { checkNotNull(Sketches.litres(it)) }
            is Sketch.WheelNuts -> wheel(canvas, area, sketch)
            is Sketch.TyrePressures -> car(canvas, area, sketch)
            is Sketch.Gaps -> gaps(canvas, area, sketch.rows)
        }
    }

    /** One bar for each value, all starting at zero, with the value as printed beside it. */
    private fun bars(canvas: Canvas, area: RectF, rows: List<NoteRow>, amount: (NoteRow) -> Double) {
        val most = rows.maxOf(amount).coerceAtLeast(0.001)
        val values = rows.maxOf { value.measureText(it.value) }.coerceAtMost(area.width() * 0.4f)
        rows.forEachIndexed { index, row ->
            val top = area.top + index * BAR_ROW * unit
            canvas.drawText(cut(row.name, label, area.width()), area.left, top + 9 * unit, label)
            val room = area.width() - values - 6 * unit
            val long = max(3 * unit, room * (amount(row) / most).toFloat())
            val bar = top + 13 * unit
            canvas.drawRoundRect(area.left, bar, area.left + room, bar + 7 * unit, 3 * unit, 3 * unit, fill(colors.soft))
            canvas.drawRoundRect(area.left, bar, area.left + long, bar + 7 * unit, 3 * unit, 3 * unit, fill(colors.strong))
            canvas.drawText(cut(row.value, value, values), area.right - values, bar + 7 * unit, value)
        }
    }

    /** A wheel seen from outside, with the turn of each nut and arrows from one to the next. */
    private fun wheel(canvas: Canvas, area: RectF, sketch: Sketch.WheelNuts) {
        val radius = min(area.width(), area.height()) / 2
        val x = area.centerX()
        val y = area.centerY()
        canvas.drawCircle(x, y, radius, fill(colors.soft))
        canvas.drawCircle(x, y, radius, line(colors.strong, 1.4f))
        canvas.drawCircle(x, y, radius * 0.82f, line(colors.strong, 0.8f))
        canvas.drawCircle(x, y, radius * 0.17f, line(colors.strong, 0.8f))
        val ring = radius * 0.52f
        fun place(position: Int): Pair<Float, Float> {
            val angle = 2 * PI * position / sketch.order.size - PI / 2
            return x + ring * cos(angle).toFloat() to y + ring * sin(angle).toFloat()
        }
        val nut = radius * 0.17f
        sketch.order.zipWithNext { from, to -> arrow(canvas, place(from), place(to), nut + 1.5f * unit) }
        sketch.order.forEachIndexed { turn, position ->
            val (at, down) = place(position)
            canvas.drawPath(hexagon(at, down, nut), fill(colors.paper))
            canvas.drawPath(hexagon(at, down, nut), line(colors.ink, 1f))
            val number = (turn + 1).toString()
            canvas.drawText(number, at - value.measureText(number) / 2, down + 3.4f * unit, value)
        }
        sketch.torque?.let { canvas.drawText(it, area.left, area.top + 10 * unit, value) }
    }

    private fun arrow(canvas: Canvas, from: Pair<Float, Float>, to: Pair<Float, Float>, margin: Float) {
        val length = hypot(to.first - from.first, to.second - from.second)
        val dx = (to.first - from.first) / length
        val dy = (to.second - from.second) / length
        val endX = to.first - dx * margin
        val endY = to.second - dy * margin
        canvas.drawLine(from.first + dx * margin, from.second + dy * margin, endX, endY, line(colors.strong, 1.2f))
        val head = 5 * unit
        canvas.drawPath(Path().apply {
            moveTo(endX, endY)
            lineTo(endX - dx * head - dy * head * 0.5f, endY - dy * head + dx * head * 0.5f)
            lineTo(endX - dx * head + dy * head * 0.5f, endY - dy * head - dx * head * 0.5f)
            close()
        }, fill(colors.strong))
    }

    private fun hexagon(x: Float, y: Float, radius: Float) = Path().apply {
        for (corner in 0 until 6) {
            val angle = PI / 3 * corner
            val at = x + radius * cos(angle).toFloat()
            val down = y + radius * sin(angle).toFloat()
            if (corner == 0) moveTo(at, down) else lineTo(at, down)
        }
        close()
    }

    /** The car from above, nose to the left, with the pressure at each axle. */
    private fun car(canvas: Canvas, area: RectF, sketch: Sketch.TyrePressures) {
        val long = min(area.width() * 0.8f, 200 * unit)
        val wide = long * 0.38f
        val left = area.centerX() - long / 2
        val top = area.top + 22 * unit + wide * 0.12f
        val body = RectF(left, top, left + long, top + wide)
        for (axle in listOf(0.2f, 0.78f)) for (side in listOf(body.top - wide * 0.07f, body.bottom - wide * 0.09f)) {
            canvas.drawRoundRect(left + long * axle - long * 0.065f, side, left + long * axle + long * 0.065f, side + wide * 0.16f, 3 * unit, 3 * unit, fill(colors.ink))
        }
        canvas.drawRoundRect(body, wide * 0.36f, wide * 0.36f, fill(colors.soft))
        canvas.drawRoundRect(body, wide * 0.36f, wide * 0.36f, line(colors.strong, 1.2f))
        canvas.drawRoundRect(left + long * 0.42f, body.top + wide * 0.14f, left + long * 0.74f, body.bottom - wide * 0.14f, wide * 0.14f, wide * 0.14f, line(colors.strong, 1f))
        canvas.drawLine(left + long * 0.08f, body.centerY(), left + long * 0.38f, body.centerY(), line(colors.strong, 0.6f))
        for ((axle, name, pressure) in listOf(Triple(0.2f, words.front, sketch.front), Triple(0.78f, words.rear, sketch.rear))) {
            val middle = left + long * axle
            fun at(paint: TextPaint, text: String) = (middle - paint.measureText(text) / 2).coerceIn(area.left, max(area.left, area.right - paint.measureText(text)))
            canvas.drawText(name, at(label, name), area.top + 10 * unit, label)
            canvas.drawText(pressure, at(value, pressure), body.bottom + wide * 0.12f + 14 * unit, value)
        }
    }

    /** Two faces with a feeler gauge between them. The gap is drawn wide, because the real one could not be seen. */
    private fun gaps(canvas: Canvas, area: RectF, rows: List<NoteRow>) {
        rows.forEachIndexed { index, row ->
            val top = area.top + index * GAP_ROW * unit
            canvas.drawText(cut(row.name, label, area.width()), area.left, top + 9 * unit, label)
            val middle = top + 28 * unit
            val face = min(46 * unit, area.width() * 0.2f)
            val open = 12 * unit
            canvas.drawRoundRect(area.left, middle - 10 * unit, area.left + face, middle + 10 * unit, 2 * unit, 2 * unit, fill(colors.soft))
            canvas.drawRoundRect(area.left, middle - 10 * unit, area.left + face, middle + 10 * unit, 2 * unit, 2 * unit, line(colors.strong, 1f))
            canvas.drawRoundRect(area.left + face + open, middle - 10 * unit, area.left + 2 * face + open, middle + 10 * unit, 2 * unit, 2 * unit, fill(colors.soft))
            canvas.drawRoundRect(area.left + face + open, middle - 10 * unit, area.left + 2 * face + open, middle + 10 * unit, 2 * unit, 2 * unit, line(colors.strong, 1f))
            // The blade of the gauge, held from above.
            canvas.drawRect(area.left + face + open / 2 - unit, middle - 15 * unit, area.left + face + open / 2 + unit, middle + 12 * unit, fill(colors.ink))
            val text = area.left + 2 * face + open + 12 * unit
            canvas.drawText(cut(row.value, value, area.right - text), text, middle + 3.5f * unit, value)
        }
    }

    private fun cut(text: String, paint: TextPaint, width: Float) = TextUtils.ellipsize(text, paint, width.coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = size * unit
        this.color = color
        typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        textLocale = Locale.getDefault()
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun line(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width * unit
    }

    private companion object {
        const val HEAD = 18f
        const val FOOT = 14f
        const val BAR_ROW = 26f
        const val GAP_ROW = 46f
    }
}
