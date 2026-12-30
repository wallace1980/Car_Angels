package com.carangels.app.ui.car

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.notes.AnswerBlock
import com.carangels.app.notes.AnswerBlocks
import com.carangels.app.notes.Sketch
import com.carangels.app.notes.SketchColors
import com.carangels.app.notes.SketchDrawer
import com.carangels.app.notes.SketchWords
import com.carangels.app.notes.Sketches
import com.carangels.app.notes.ValueCheck
import com.carangels.app.ui.theme.Accent

/** An answer as a small workshop manual: headings, numbered steps and tables. */
@Composable
fun AnswerView(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { AnswerBlocks.of(text) }
    SelectionContainer(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEachIndexed { index, block ->
                when (block) {
                    is AnswerBlock.Heading -> Text(
                        block.text,
                        Modifier.padding(top = if (index == 0) 0.dp else 8.dp),
                        color = Accent.LAVENDER.colors.ink,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    is AnswerBlock.Text -> Text(bold(block.text))
                    is AnswerBlock.Item -> Item(block)
                    is AnswerBlock.Table -> AnswerTable(block)
                }
            }
            if (ValueCheck.MARK in text) Text(stringResource(R.string.assistant_unchecked), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Item(item: AnswerBlock.Item) {
    Row(Modifier.padding(start = (item.level * 14).dp), Arrangement.spacedBy(10.dp)) {
        if (item.number != null) {
            val accent = Accent.LAVENDER.colors
            Box(Modifier.size(24.dp).clip(CircleShape).background(accent.container), Alignment.Center) {
                Text(item.number.toString(), style = MaterialTheme.typography.labelLarge, color = accent.ink)
            }
        } else {
            Text("•")
        }
        Text(bold(item.text), Modifier.weight(1f))
    }
}

@Composable
fun AnswerTable(table: AnswerBlock.Table) {
    val accent = Accent.LAVENDER.colors
    val shape = MaterialTheme.shapes.small
    // Columns with long texts get more room, within limits, so three columns stay readable on a phone.
    val weights = remember(table) {
        table.header.indices.map { column ->
            val cells = table.rows.map { it[column] } + table.header[column]
            // The longest word must fit, with the space around it.
            val word = cells.maxOf { cell -> cell.split(' ', '-', '/').maxOf { it.length } }
            maxOf(cells.maxOf { it.length }.coerceAtMost(24), word + 3).coerceIn(9, 26).toFloat()
        }
    }
    // A column with only a word or a number, such as the source, is exactly as wide as that, so nothing in it breaks.
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val density = LocalDensity.current
    val widths = remember(table, style, density) {
        table.header.indices.map { column ->
            val cells = table.rows.map { it[column] } + table.header[column]
            if (cells.any { it.length > SHORT_CELL }) return@map null
            with(density) { cells.maxOf { measurer.measure(bold(it), style.copy(fontWeight = FontWeight.SemiBold), softWrap = false).size.width }.toDp() } + 18.dp
        }.takeIf { all -> all.any { it == null } } ?: table.header.map { null }
    }
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        (listOf(table.header) + table.rows).forEachIndexed { index, row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                    .background(if (index == 0) accent.container else if (index % 2 == 0) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                row.forEachIndexed { column, cell ->
                    Text(
                        bold(cell),
                        (widths[column]?.let(Modifier::width) ?: Modifier.weight(weights[column])).fillMaxHeight().padding(horizontal = 8.dp, vertical = 6.dp),
                        style = style,
                        color = if (index == 0) accent.ink else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (index == 0) FontWeight.SemiBold else null,
                    )
                }
            }
        }
    }
}

/** A table column with nothing longer than this does not take part in sharing the width. */
private const val SHORT_CELL = 9

/** Charts and drawings the app makes from the values of an answer. */
@Composable
fun SketchList(text: String, modifier: Modifier = Modifier) {
    val sketches = remember(text) { Sketches.of(text) }
    if (sketches.isEmpty()) return
    val resources = LocalResources.current
    val density = LocalDensity.current
    val accent = Accent.LAVENDER.colors
    val scheme = MaterialTheme.colorScheme
    val drawer = remember(resources, density, scheme) {
        val colors = SketchColors(scheme.surfaceContainerLowest.toArgb(), scheme.onSurface.toArgb(), scheme.onSurfaceVariant.toArgb(), scheme.outlineVariant.toArgb(), accent.container.toArgb(), accent.strong.toArgb())
        // A point of the drawing is a little larger than a dp, so its text is as large as the text beside it.
        SketchDrawer(resources.sketchWords(), colors, with(density) { 1.3.dp.toPx() * fontScale })
    }
    Column(modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        sketches.forEach { sketch: Sketch ->
            val description = drawer.describe(sketch)
            Canvas(Modifier.fillMaxWidth().height(with(density) { drawer.height(sketch).toDp() }).semantics { contentDescription = description }) {
                drawIntoCanvas { drawer.draw(it.nativeCanvas, sketch, 0f, 0f, size.width) }
            }
        }
    }
}

fun Resources.sketchWords() = SketchWords(
    torques = getString(R.string.sketch_torques),
    wheelNuts = getString(R.string.sketch_wheel_nuts),
    tyres = getString(R.string.sketch_tyres),
    gaps = getString(R.string.sketch_gaps),
    fluids = getString(R.string.sketch_fluids),
    front = getString(R.string.sketch_front),
    rear = getString(R.string.sketch_rear),
    origin = getString(R.string.sketch_origin),
)

/** Models mark key terms as **bold**. Shows them that way instead of printing the asterisks. */
fun bold(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}
