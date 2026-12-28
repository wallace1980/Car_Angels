package com.carangels.app.ui.car.service

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.ServiceWithRecords
import com.carangels.app.notes.StepAction
import com.carangels.app.service.Timetable
import com.carangels.app.service.Timetable.Mark
import com.carangels.app.ui.theme.Accent
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

private val ROW = 52.dp
private val COLUMN = 62.dp
private val NAMES = 142.dp

/** The coming services, as the chart in a service book: jobs on the left, one column for each stop. */
@Composable
fun TimetableView(table: Timetable, unit: DistanceUnit, onOpen: (ServiceWithRecords) -> Unit, modifier: Modifier = Modifier) {
    val sage = Accent.SAGE.colors
    val titles = table.columns.map { column ->
        column.distance?.let { NumberFormat.getIntegerInstance().format(it) } ?: checkNotNull(column.month).format(DateTimeFormatter.ofPattern("MMM\nyyyy"))
    }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)) {
            Column(Modifier.width(NAMES)) {
                Cell(NAMES, sage.container) {
                    Text(if (table.columns.first().distance != null) unit.symbol else stringResource(R.string.timetable_from), Modifier.padding(horizontal = 10.dp), color = sage.ink, style = MaterialTheme.typography.labelLarge)
                }
                table.rows.forEachIndexed { index, row ->
                    val item = row.due.service.item
                    val said = describe(row, titles)
                    Box(
                        Modifier.fillMaxWidth().height(ROW).background(stripe(index)).clickable { onOpen(row.due.service) }.padding(horizontal = 10.dp)
                            .clearAndSetSemantics { contentDescription = said },
                        Alignment.CenterStart,
                    ) { Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                Cell(NAMES, MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(stringResource(R.string.timetable_jobs), Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            // Only the stops scroll, so the names of the jobs stay in sight.
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                table.columns.forEachIndexed { column, _ ->
                    Column(Modifier.width(COLUMN)) {
                        Cell(COLUMN, if (column == 0) sage.strong else sage.container) {
                            Text(
                                titles[column], Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                                color = if (column == 0) onStrong() else sage.ink,
                            )
                        }
                        table.rows.forEachIndexed { index, row ->
                            Box(Modifier.width(COLUMN).height(ROW).background(stripe(index)).clearAndSetSemantics {}, Alignment.Center) {
                                MarkBox(row.marks[column], StepAction.of(row.due.service.item.title))
                            }
                        }
                        Cell(COLUMN, MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(table.load[column].toString(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Mark.DUE to R.string.timetable_due, Mark.LATE to R.string.timetable_late, Mark.UNKNOWN to R.string.timetable_unknown)
                .filter { (mark, _) -> table.rows.any { mark in it.marks } }
                .forEach { (mark, text) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MarkBox(mark, StepAction.OTHER, 22.dp)
                        Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
        }
    }
}

@Composable
private fun onStrong(): Color = MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
private fun stripe(index: Int): Color = if (index % 2 == 0) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer

@Composable
private fun Cell(width: Dp, color: Color, content: @Composable () -> Unit) {
    Box(Modifier.width(width).height(44.dp).background(color), Alignment.CenterStart) { content() }
}

/** The picture tells what to do, the frame and colour tell when. */
@Composable
private fun MarkBox(mark: Mark, action: StepAction, size: Dp = 32.dp) {
    if (mark == Mark.NONE) return
    val shape = RoundedCornerShape(8.dp)
    val sage = Accent.SAGE.colors
    val color = when (mark) {
        Mark.LATE -> StateColors.critical
        Mark.DUE -> sage.strong
        else -> Color.Transparent
    }
    val ink = if (mark == Mark.UNKNOWN) MaterialTheme.colorScheme.onSurfaceVariant else if (mark == Mark.LATE) Color.White else onStrong()
    Box(
        Modifier.size(size).clip(shape).background(color).then(if (mark == Mark.UNKNOWN) Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, shape) else Modifier),
        Alignment.Center,
    ) {
        Icon(painterResource(if (mark == Mark.LATE) R.drawable.ic_warning else action.icon), contentDescription = null, Modifier.size(size * 0.6f), tint = ink)
    }
}

/** A row in words, for owners who listen to the screen. */
@Composable
private fun describe(row: Timetable.Row, titles: List<String>): String {
    val stops = row.marks.indices.filter { row.marks[it] == Mark.DUE }.joinToString { titles[it].replace('\n', ' ') }
    return listOfNotNull(
        row.due.service.item.title.trimEnd('.'),
        if (Mark.LATE in row.marks) stringResource(R.string.timetable_late) else null,
        if (Mark.UNKNOWN in row.marks) stringResource(R.string.timetable_unknown) else null,
        if (stops.isEmpty()) null else "${stringResource(R.string.timetable_due)} $stops",
    ).joinToString(". ")
}
