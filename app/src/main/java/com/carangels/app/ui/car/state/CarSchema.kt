package com.carangels.app.ui.car.state

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carangels.app.data.CarArea
import com.carangels.app.data.PointLevel
import com.carangels.app.state.CarCondition

private const val WIDTH = 400f
private const val HEIGHT = 178f

/** The place of a section in the drawing, in its own units. */
private class Mark(val area: CarArea, val x: Float, val y: Float)

private val ABOVE = listOf(
    Mark(CarArea.ELECTRICS, 62f, 78f), Mark(CarArea.ENGINE, 104f, 72f), Mark(CarArea.EXTERIOR, 166f, 46f), Mark(CarArea.INTERIOR, 226f, 72f), Mark(CarArea.BODYWORK, 336f, 72f),
)
private val BELOW = listOf(
    Mark(CarArea.TYRES, 78f, 141f), Mark(CarArea.FLUIDS, 119f, 116f), Mark(CarArea.GEARBOX, 166f, 111f), Mark(CarArea.CHASSIS, 283f, 101f), Mark(CarArea.BRAKES, 312f, 120f),
)

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

private val BODY = path(
    "M18,104 C16,92 20,82 34,78 C62,70 104,64 146,61 C160,48 178,33 200,30 C226,27 252,29 268,36 C284,43 296,54 306,62 C330,63 356,67 372,76 C382,82 386,94 384,106 C383,112 378,115 370,115 " +
        "L344,115 A34,34 0 0 0 280,115 L124,115 A34,34 0 0 0 60,115 L30,115 C22,115 19,111 18,104 Z",
)
private val SCREEN = path("M156,61 C168,49 184,38 198,36 L204,36 L200,61 Z")
private val REAR_WINDOW = path("M212,36 C236,34 254,37 266,43 C276,48 285,55 291,61 L208,61 Z")
private val SEAT = path("M216,96 L214,88 C214,84 217,82 221,82 L240,82 L248,54 C249,50 253,49 256,51 C259,53 259,56 258,59 L250,92 C249,95 247,96 244,96 Z")
private val WHEEL = path("M189,64 L200,84")
private val ENGINE = path("M88,72 H124 V80 H134 V102 H124 V106 H84 V98 H78 V82 H84 V76 H88 Z")
private val GEARBOX = path("M134,82 L150,86 H178 L186,92 V104 L176,108 H150 L134,104 Z")
private val SHAFT = path("M186,97 H296 M186,101 H296")
private val SUMP = path("M88,108 H122 L116,118 H94 Z")
private val SPRING = path("M283,66 L292,70 L276,75 L292,80 L276,85 L292,90 L276,95 L283,99 M283,60 V66 M283,99 V106")

/** The car from the side with its parts in the colours of their state, and a sign for each section around it. */
@Composable
fun CarSchema(condition: CarCondition, selected: CarArea?, modifier: Modifier = Modifier, onSelect: (CarArea) -> Unit) {
    val levels = condition.areas.associate { it.area to it.level }
    fun level(area: CarArea) = levels[area] ?: PointLevel.UNKNOWN
    val colors = CarArea.entries.associateWith { level(it).color }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    val line = MaterialTheme.colorScheme.outline
    Column(modifier.fillMaxWidth()) {
        Signs(ABOVE, ::level, selected, onSelect)
        Canvas(Modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).clearAndSetSemantics { }) {
            val unit = size.width / WIDTH
            scale(unit, unit, Offset.Zero) { car(colors, ink, paper) }
            // From each sign to its part. The signs stand in five columns of the same width.
            for ((marks, edge) in listOf(ABOVE to 0f, BELOW to HEIGHT)) marks.forEachIndexed { index, mark ->
                val from = Offset(size.width * (index + 0.5f) / marks.size, edge * unit)
                val to = Offset(mark.x * unit, mark.y * unit)
                val bend = Offset(from.x, (if (edge == 0f) 14f else HEIGHT - 16f) * unit)
                drawLine(line, from, bend, 1.dp.toPx())
                drawLine(line, bend, to, 1.dp.toPx())
                drawCircle(paper, 4.dp.toPx(), to)
                drawCircle(ink, 2.5.dp.toPx(), to)
            }
        }
        Signs(BELOW, ::level, selected, onSelect)
    }
}

private fun DrawScope.car(colors: Map<CarArea, Color>, ink: Color, paper: Color) {
    fun of(area: CarArea) = colors.getValue(area)
    val outline = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun part(path: Path, area: CarArea) {
        drawPath(path, paper)
        drawPath(path, of(area).copy(alpha = 0.55f))
        drawPath(path, ink, style = outline)
    }
    drawLine(ink.copy(alpha = 0.4f), Offset(4f, 152f), Offset(396f, 152f), 1.4f)
    drawPath(BODY, of(CarArea.BODYWORK).copy(alpha = 0.22f))
    drawPath(BODY, of(CarArea.BODYWORK), style = Stroke(3.6f, join = StrokeJoin.Round))
    drawPath(BODY, ink, style = Stroke(1.2f, join = StrokeJoin.Round))
    for (glass in listOf(SCREEN, REAR_WINDOW)) part(glass, CarArea.EXTERIOR)
    part(SEAT, CarArea.INTERIOR)
    drawPath(WHEEL, ink, style = Stroke(5f, cap = StrokeCap.Round))
    drawPath(WHEEL, of(CarArea.INTERIOR), style = Stroke(2.6f, cap = StrokeCap.Round))
    drawPath(SHAFT, ink, style = outline)
    part(GEARBOX, CarArea.GEARBOX)
    part(ENGINE, CarArea.ENGINE)
    part(SUMP, CarArea.FLUIDS)
    // Battery, with its two poles.
    for (pole in listOf(52f, 64f)) drawRect(ink, Offset(pole, 80f), Size(5f, 4f))
    drawRoundRect(paper, Offset(48f, 84f), Size(25f, 14f), CornerRadius(2f))
    drawRoundRect(of(CarArea.ELECTRICS).copy(alpha = 0.55f), Offset(48f, 84f), Size(25f, 14f), CornerRadius(2f))
    drawRoundRect(ink, Offset(48f, 84f), Size(25f, 14f), CornerRadius(2f), style = outline)
    // Lamps, front and rear.
    for ((x, wide) in listOf(24f to 9f, 372f to 8f)) {
        drawOval(of(CarArea.EXTERIOR), Offset(x, 86f), Size(wide, 13f))
        drawOval(ink, Offset(x, 86f), Size(wide, 13f), style = outline)
    }
    for (x in listOf(92f, 312f)) {
        val centre = Offset(x, 120f)
        drawCircle(paper, 31f, centre)
        drawCircle(of(CarArea.TYRES).copy(alpha = 0.75f), 26f, centre, style = Stroke(9f))
        drawCircle(ink, 30.5f, centre, style = outline)
        drawCircle(ink, 21.5f, centre, style = outline)
        drawCircle(of(CarArea.BRAKES).copy(alpha = 0.6f), 14.5f, centre)
        drawCircle(ink, 14.5f, centre, style = outline)
        drawCircle(paper, 5f, centre)
        drawCircle(ink, 5f, centre, style = outline)
    }
    // The spring stands beside the rear wheel, as if the body were cut open.
    drawPath(SPRING, ink, style = Stroke(4.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(SPRING, of(CarArea.CHASSIS), style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun Signs(marks: List<Mark>, level: (CarArea) -> PointLevel, selected: CarArea?, onSelect: (CarArea) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        marks.forEach { mark ->
            val name = stringResource(mark.area.label)
            val state = level(mark.area)
            val said = "$name: ${stringResource(state.label)}"
            val chosen = mark.area == selected
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                    .background(if (chosen) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(mark.area) }
                    .padding(vertical = 6.dp, horizontal = 1.dp)
                    .clearAndSetSemantics {
                        contentDescription = said
                        onClick { onSelect(mark.area); true }
                    },
                Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(mark.area.accent.colors.container).border(3.dp, state.color, CircleShape), Alignment.Center) {
                        Icon(painterResource(mark.area.icon), contentDescription = null, Modifier.size(20.dp), tint = mark.area.accent.colors.ink)
                    }
                    Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp).size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest), Alignment.Center) {
                        Icon(painterResource(state.icon), contentDescription = null, Modifier.size(15.dp), tint = state.color)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.TopCenter) {
                    Text(name, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, style = labelStyle(constraints.maxWidth))
                }
            }
        }
    }
}

/** Letters so small that the longest word of all names, such as "Carrosserie", fits into [width] and is never broken. */
@Composable
private fun labelStyle(width: Int): TextStyle {
    val style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp)
    val measurer = rememberTextMeasurer()
    val words = (ABOVE + BELOW).flatMap { stringResource(it.area.label).split(' ', '-') }
    return remember(width, style, words) {
        // Letters do not shrink evenly, so each size is measured.
        generateSequence(style) { it.copy(fontSize = it.fontSize * 0.95f) }.take(12).let { sizes ->
            sizes.firstOrNull { size -> words.all { measurer.measure(it, size, softWrap = false).size.width < width } } ?: sizes.last()
        }
    }
}
