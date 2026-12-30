package com.carangels.app.notes

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import com.carangels.app.guide.Schematic
import com.carangels.app.guide.Schematic.Style
import com.carangels.app.ui.theme.Accent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin

/** Draws a [Schematic] on any Android canvas. Always on white paper, like the drawings of a manual, so the screen and the note show the same picture. */
class SchematicDrawer {
    private val paths = HashMap<String, Path>()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PAPER
        textSize = 10f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun height(schematic: Schematic, width: Float) = schematic.height * width / Schematic.WIDTH

    fun draw(canvas: Canvas, schematic: Schematic, x: Float, y: Float, width: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(width / Schematic.WIDTH, width / Schematic.WIDTH)
        canvas.clipRect(0f, 0f, Schematic.WIDTH, schematic.height)
        for (shape in schematic.shapes) when (shape) {
            is Schematic.Figure -> figure(canvas, shape)
            is Schematic.Arrow -> arrow(canvas, shape)
            is Schematic.Turn -> turn(canvas, shape)
            is Schematic.Number -> Unit
        }
        // The numbers lie on top of everything.
        val numbers = schematic.shapes.filterIsInstance<Schematic.Number>()
        for (number in numbers) number.at?.let { (toX, toY) ->
            canvas.drawLine(number.x, number.y, toX, toY, line(INK, 1f))
            canvas.drawCircle(toX, toY, 2f, fill(INK))
        }
        for (number in numbers) badge(canvas, number.text, number.x, number.y)
        canvas.restore()
    }

    fun badge(canvas: Canvas, text: String, x: Float, y: Float) {
        canvas.drawCircle(x, y, 9f, fill(PAPER))
        canvas.drawCircle(x, y, 8f, fill(INK))
        canvas.drawText(text, x, y + 3.6f, digits)
    }

    private fun figure(canvas: Canvas, figure: Schematic.Figure) {
        val path = paths.getOrPut(figure.path) { PathParser().parsePathString(figure.path).toPath().asAndroidPath() }
        when (figure.style) {
            Style.PART -> area(canvas, path, PART)
            Style.METAL -> area(canvas, path, METAL)
            Style.FOCUS -> area(canvas, path, FOCUS)
            Style.DARK -> area(canvas, path, INK)
            Style.WHITE -> area(canvas, path, PAPER)
            Style.FLUID -> canvas.drawPath(path, fill(FOCUS).apply { alpha = 97 })
            Style.LINE -> canvas.drawPath(path, line(INK, 1.3f))
            Style.THICK -> canvas.drawPath(path, line(INK, 3f))
            Style.THIN -> canvas.drawPath(path, line(FADED, 0.8f))
            Style.DASH -> canvas.drawPath(path, line(FADED, 1f).apply { pathEffect = DASH })
        }
    }

    private fun area(canvas: Canvas, path: Path, color: Int) {
        canvas.drawPath(path, fill(color))
        canvas.drawPath(path, line(INK, 1.2f))
    }

    private fun arrow(canvas: Canvas, arrow: Schematic.Arrow) {
        val length = hypot(arrow.toX - arrow.x, arrow.toY - arrow.y)
        val dx = (arrow.toX - arrow.x) / length
        val dy = (arrow.toY - arrow.y) / length
        // A white edge keeps it apart from the parts behind it.
        for ((color, width) in EDGED) canvas.drawLine(arrow.x, arrow.y, arrow.toX - dx * 5, arrow.toY - dy * 5, line(color, width))
        head(canvas, arrow.toX, arrow.toY, dx, dy)
    }

    private fun turn(canvas: Canvas, turn: Schematic.Turn) {
        val way = sign(turn.to - turn.from)
        val short = (5 / turn.radius * 180 / PI).toFloat()
        val area = RectF(turn.x - turn.radius, turn.y - turn.radius, turn.x + turn.radius, turn.y + turn.radius)
        for ((color, width) in EDGED) canvas.drawArc(area, turn.from, way * (abs(turn.to - turn.from) - short), false, line(color, width))
        val end = turn.to * PI / 180
        val before = (turn.to - way * 10) * PI / 180
        head(canvas, turn.x + turn.radius * cos(end).toFloat(), turn.y + turn.radius * sin(end).toFloat(), -sin(before).toFloat() * way, cos(before).toFloat() * way)
    }

    private fun head(canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float) = canvas.drawPath(Path().apply {
        moveTo(x, y)
        lineTo(x - dx * HEAD - dy * HEAD * 0.55f, y - dy * HEAD + dx * HEAD * 0.55f)
        lineTo(x - dx * HEAD + dy * HEAD * 0.55f, y - dy * HEAD - dx * HEAD * 0.55f)
        close()
    }, fill(INK))

    private fun fill(color: Int) = fill.apply { this.color = color }

    private fun line(color: Int, width: Float) = line.apply {
        this.color = color
        strokeWidth = width
        pathEffect = null
    }

    private companion object {
        const val PAPER = Color.WHITE
        const val HEAD = 9f
        val INK = Color.rgb(0x1E, 0x24, 0x28)
        val FADED = Color.rgb(0x52, 0x5D, 0x66)
        val METAL = Color.rgb(0xD5, 0xDC, 0xE1)
        val PART = Accent.LAVENDER.print.container.toArgb()
        val FOCUS = Accent.LAVENDER.print.strong.toArgb()
        val DASH = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        val EDGED = listOf(PAPER to 5f, INK to 2.4f)
    }
}
