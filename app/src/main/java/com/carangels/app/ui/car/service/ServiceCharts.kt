package com.carangels.app.ui.car.service

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.carangels.app.ui.theme.isDark
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.FaultLevel
import com.carangels.app.data.InspectionWithFaults
import com.carangels.app.data.OdometerReading
import com.carangels.app.service.DueState
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Colours that only ever mean a state, always next to an icon or a word. */
object StateColors {
    val good = Color(0xFF0AAC23)
    val warning = Color(0xFFFBB315)
    val serious = Color(0xFFF18A59)
    val critical = Color(0xFFDC3C3D)
}

val DueState.color: Color
    @Composable get() = when (this) {
        DueState.OVERDUE -> StateColors.critical
        DueState.SOON -> StateColors.warning
        DueState.OK -> StateColors.good
        DueState.NEVER_LOGGED -> MaterialTheme.colorScheme.outline
    }

val DueState.icon: ImageVector
    get() = when (this) {
        DueState.OVERDUE -> Icons.Default.Warning
        DueState.SOON -> Icons.Default.DateRange
        DueState.OK -> Icons.Default.CheckCircle
        DueState.NEVER_LOGGED -> Icons.Default.Info
    }

val DueState.label: Int
    get() = when (this) {
        DueState.OVERDUE -> R.string.due_overdue
        DueState.SOON -> R.string.due_soon
        DueState.OK -> R.string.due_ok
        DueState.NEVER_LOGGED -> R.string.due_never
    }

val FaultLevel.color: Color
    get() = when (this) {
        FaultLevel.MINOR -> StateColors.warning
        FaultLevel.MAJOR -> StateColors.serious
        FaultLevel.DANGEROUS -> StateColors.critical
    }

val FaultLevel.label: Int
    get() = when (this) {
        FaultLevel.MINOR -> R.string.fault_minor
        FaultLevel.MAJOR -> R.string.fault_major
        FaultLevel.DANGEROUS -> R.string.fault_dangerous
    }

/** Asked for every time, because the language of the app can change. */
private val DATE get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val MONTH = DateTimeFormatter.ofPattern("MMM yyyy")

fun LocalDate.shown(): String = format(DATE)
fun LocalDate.shownMonth(): String = YearMonth.from(this).format(MONTH)

@Composable
fun StateLabel(state: DueState) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(state.icon, contentDescription = null, Modifier.size(18.dp), tint = state.color)
        Text(stringResource(state.label), style = MaterialTheme.typography.labelLarge)
    }
}

/** Grows from zero when it appears. */
@Composable
private fun grown(value: Float): Float {
    var shown by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(value) { shown = value }
    return animateFloatAsState(shown, tween(900, easing = FastOutSlowInEasing), label = "grow").value
}

/**
 * How much of an interval has passed, as a round instrument.
 *
 * @param text the same value in words, in the middle
 */
@Composable
fun Dial(used: Float, color: Color, text: String) {
    val sweep = grown(used.coerceIn(0f, 1f)) * DIAL
    val track = MaterialTheme.colorScheme.surfaceContainerLowest
    val marks = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(112.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 11.dp.toPx()
            val start = 90f + (360 - DIAL) / 2
            val box = Size(size.width - width, size.height - width)
            val stroke = Stroke(width, cap = StrokeCap.Round)
            drawArc(track, start, DIAL, false, Offset(width / 2, width / 2), box, style = stroke)
            if (sweep > 0.5f) drawArc(color, start, sweep, false, Offset(width / 2, width / 2), box, style = stroke)
            for (tick in 0..10) {
                rotate(start + 90 + DIAL * tick / 10) {
                    drawLine(marks, Offset(center.x, width * 1.5f), Offset(center.x, width * 1.5f + 4.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

private const val DIAL = 270f

/** How much of an interval has passed. */
@Composable
fun Meter(state: DueState, used: Float) {
    val shape = RoundedCornerShape(4.dp)
    val shown = grown(used.coerceIn(0f, 1f))
    Box(Modifier.fillMaxWidth().height(8.dp).clip(shape).background(state.color.copy(alpha = 0.2f))) {
        Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(shape).background(state.color))
    }
}

/**
 * The odometer over time, with a line where the next service falls due. Tap to read a point.
 *
 * @param dueAt the name and odometer reading, in kilometres, of the next service that depends on distance
 * @param events what happened on a day, for the text above the chart
 */
@Composable
fun OdometerChart(readings: List<OdometerReading>, unit: DistanceUnit, dueAt: Pair<String, Int>?, events: (LocalDate) -> String?) {
    var selected by remember(readings) { mutableIntStateOf(readings.lastIndex) }
    val line = if (isDark) Color(0xFF6FB6A4) else Color(0xFF2E7F70)
    val drawn = grown(1f)
    val surface = MaterialTheme.colorScheme.surfaceContainerLowest
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val small = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()

    val point = readings[selected]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(unit.format(point.km), style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(point.readOn.shown(), events(point.readOn)).joinToString(". "),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
        val values = readings.map { unit.fromKm(it.km) }
        val due = dueAt?.let { unit.fromKm(it.second) }
        val ticks = niceTicks(values.min(), maxOf(values.max(), due ?: 0))
        val description = stringResource(R.string.chart_odometer_description, unit.format(readings.first().km), unit.format(readings.last().km))
        val dueLabel = dueAt?.let { stringResource(R.string.chart_next, unit.format(it.second)) }

        Canvas(
            Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = description }.pointerInput(readings) {
                detectTapGestures { tap ->
                    val plot = plot(size.width.toFloat(), size.height.toFloat())
                    selected = readings.indices.minBy { abs(plot.x(readings, it) - tap.x) }
                }
            },
        ) {
            val plot = plot(size.width, size.height)
            fun y(value: Int) = plot.bottom - (value - ticks.first()).toFloat() / (ticks.last() - ticks.first()) * plot.height

            for (tick in ticks) {
                drawLine(grid, Offset(plot.left, y(tick)), Offset(plot.right, y(tick)), 1.dp.toPx())
                label(measurer, compact(tick), small.copy(color = muted), plot.left - 6.dp.toPx(), y(tick), Side.LEFT)
            }
            val first = readings.first().readOn
            val last = readings.last().readOn
            val below = plot.bottom + 12.dp.toPx()
            label(measurer, first.shownMonth(), small.copy(color = muted), plot.left, below, Side.RIGHT)
            label(measurer, last.shownMonth(), small.copy(color = muted), plot.right, below, Side.LEFT)

            if (due != null && dueLabel != null) {
                drawLine(
                    muted, Offset(plot.left, y(due)), Offset(plot.right, y(due)), 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                )
                label(measurer, dueLabel, small.copy(color = ink), plot.left + 4.dp.toPx(), y(due) - 10.dp.toPx(), Side.RIGHT, plot.width)
            }
            val points = readings.indices.map { Offset(plot.x(readings, it), y(values[it])) }
            val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            val area = Path().apply { addPath(path); lineTo(points.last().x, plot.bottom); lineTo(points.first().x, plot.bottom); close() }
            // The line is drawn from left to right when the chart appears.
            clipRect(right = plot.left + (size.width - plot.left) * drawn) {
                drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.28f), line.copy(alpha = 0.02f)), plot.top, plot.bottom))
                drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                points.forEachIndexed { i, p ->
                    val radius = if (i == selected) 6.dp else 4.dp
                    drawCircle(surface, (radius + 2.dp).toPx(), p)
                    drawCircle(line, radius.toPx(), p)
                }
            }
        }
        dueAt?.let { Text(stringResource(R.string.chart_next_name, it.first), style = MaterialTheme.typography.bodyMedium, color = muted) }
    }
}

private fun androidx.compose.ui.unit.Density.plot(width: Float, height: Float) =
    Rect(48.dp.toPx(), 16.dp.toPx(), width - 10.dp.toPx(), height - 24.dp.toPx())

private fun Rect.x(readings: List<OdometerReading>, index: Int): Float {
    val first = readings.first().readOn.toEpochDay()
    val span = (readings.last().readOn.toEpochDay() - first).coerceAtLeast(1)
    return left + (readings[index].readOn.toEpochDay() - first).toFloat() / span * width
}

private enum class Side { LEFT, RIGHT, CENTRE }

/** Text beside a point, centred on its height. */
private fun DrawScope.label(
    measurer: TextMeasurer, text: String, style: TextStyle, x: Float, y: Float, side: Side, maxWidth: Float = size.width,
) {
    val layout = measurer.measure(
        text, style, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, maxLines = 1,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)),
    )
    val left = when (side) {
        Side.LEFT -> x - layout.size.width
        Side.RIGHT -> x
        Side.CENTRE -> x - layout.size.width / 2f
    }
    drawText(layout, topLeft = Offset(left, y - layout.size.height / 2f))
}

/** Three to five round numbers that cover the range. */
fun niceTicks(min: Int, max: Int): List<Int> {
    val range = (max - min).coerceAtLeast(10)
    val rough = range / 3.0
    val power = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= rough } * power
    val from = (floor(min / step) * step).toInt()
    val to = (ceil(maxOf(max, min + 1) / step) * step).toInt()
    return (from..to step step.toInt().coerceAtLeast(1)).toList()
}

private fun compact(value: Int): String =
    if (value >= 10_000) "${NumberFormat.getInstance().apply { maximumFractionDigits = 1 }.format(value / 1000.0)}K"
    else NumberFormat.getIntegerInstance().format(value)

/** Faults found at the latest inspections, oldest on the left. */
@Composable
fun FaultChart(inspections: List<InspectionWithFaults>) {
    val shown = inspections.take(6).reversed()
    val most = shown.maxOf { it.faults.size }.coerceAtLeast(1)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val axis = MaterialTheme.colorScheme.outline
    val small = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val description = shown.joinToString { "${it.inspection.inspectedOn.year}: ${it.faults.size}" }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FaultLevel.entries.forEach { level ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(level.color))
                    Text(stringResource(level.label), style = small)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = description }) {
            val top = 20.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            val slot = size.width / shown.size
            val width = minOf(24.dp.toPx(), slot * 0.6f)
            val gap = 2.dp.toPx()
            shown.forEachIndexed { index, inspection ->
                val centre = slot * (index + 0.5f)
                var y = bottom
                val parts = FaultLevel.entries.map { level -> level to inspection.faults.count { it.level == level } }.filter { it.second > 0 }
                parts.forEachIndexed { part, (level, count) ->
                    val height = count.toFloat() / most * (bottom - top)
                    val box = Rect(centre - width / 2, y - height, centre + width / 2, y - if (part > 0) gap else 0f)
                    if (part == parts.lastIndex) {
                        val round = CornerRadius(4.dp.toPx())
                        drawPath(Path().apply { addRoundRect(RoundRect(box, topLeft = round, topRight = round)) }, level.color)
                    } else {
                        drawRect(level.color, box.topLeft, Size(box.width, box.height))
                    }
                    y -= height
                }
                label(measurer, inspection.faults.size.toString(), small.copy(color = ink), centre, y - 10.dp.toPx(), Side.CENTRE)
                // Months tell a retest from the failed inspection before it. More bars leave room for the year only.
                val day = inspection.inspection.inspectedOn
                label(measurer, if (shown.size <= 4) day.shownMonth() else day.year.toString(), small.copy(color = muted), centre, bottom + 12.dp.toPx(), Side.CENTRE)
            }
            drawLine(axis, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
        }
    }
}
