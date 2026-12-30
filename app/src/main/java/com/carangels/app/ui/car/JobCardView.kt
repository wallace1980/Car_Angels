package com.carangels.app.ui.car

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.ShownPage
import com.carangels.app.guide.JobCard
import com.carangels.app.guide.Schematic
import com.carangels.app.guide.StepSchematic
import com.carangels.app.notes.AnswerBlock
import com.carangels.app.notes.NoteText
import com.carangels.app.notes.SchematicDrawer
import com.carangels.app.notes.StepAction
import com.carangels.app.notes.StepFigures
import com.carangels.app.notes.ValueCheck
import com.carangels.app.notes.caption
import com.carangels.app.ui.theme.Accent

/** The drawings for the steps of a card, by the number of the step from 0. */
private class StepPictures(val schematics: Map<Int, StepSchematic> = emptyMap(), val figures: Map<Int, List<StepFigures.Figure>> = emptyMap())

/**
 * A job card as a mechanic reads it: warnings first, then what is needed, the values, and one box for each step with its
 * drawing.
 *
 * @param pages those the card cites. Empty while it is being written.
 */
@Composable
fun JobCardView(card: JobCard, viewModel: CarViewModel, pages: List<ShownPage>, onOpen: (ShownPage) -> Unit, modifier: Modifier = Modifier) {
    val pictures by produceState(StepPictures(), card.steps, pages) {
        // The app's own drawings are there at once. Those of the manual have to be cut out of its pages.
        val schematics = viewModel.schematics(card)
        value = StepPictures(schematics, value.figures)
        value = StepPictures(schematics, viewModel.figures(card, pages))
    }
    val words = LocalResources.current
    val headings = remember(words) { JobCard.Headings.of(words) }
    SelectionContainer(modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(card.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            headings.intro(card)?.let { Text(it) }
            Notice(R.string.guide_notices, R.drawable.ic_error, Accent.BUTTER, card.notices)
            Notice(R.string.guide_safety, R.drawable.ic_warning, Accent.ROSE, card.safety)
            Listing(headings.tools, card.tools)
            Listing(headings.parts, card.parts)
            Section(headings.values) {
                if (card.values.isEmpty()) Text(headings.noValues)
                else AnswerTable(AnswerBlock.Table(listOf(headings.part, headings.value, headings.source), card.values.map { listOf(it.name, it.value, it.source?.let { number -> "[$number]" } ?: "–") }))
            }
            Text(headings.steps, Modifier.padding(top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            card.steps.forEachIndexed { index, step -> Step(index + 1, step, pictures.schematics[index], pictures.figures[index].orEmpty(), onOpen) }
            Listing(headings.checks, card.checks)
            Text(headings.origin, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if ((card.steps + card.values.map { it.value } + card.parts + card.tools).any { ValueCheck.MARK in it }) {
                Text(stringResource(R.string.assistant_unchecked), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    content()
}

@Composable
private fun Listing(title: String, lines: List<String>) {
    if (lines.isNotEmpty()) Section(title) { lines.forEach { Bullet(it) } }
}

@Composable
private fun Bullet(text: String, color: Color = Color.Unspecified) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("•", color = color)
    Text(bold(text), Modifier.weight(1f), color = color)
}

@Composable
private fun Notice(@StringRes title: Int, @DrawableRes icon: Int, accent: Accent, lines: List<String>) {
    if (lines.isEmpty()) return
    val colors = accent.colors
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.container).padding(14.dp), Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = colors.ink)
            Text(stringResource(title), Modifier.semantics { heading() }, color = colors.ink, style = MaterialTheme.typography.titleMedium)
        }
        lines.forEach { Bullet(it, colors.ink) }
    }
}

@Composable
private fun Step(number: Int, step: String, schematic: StepSchematic?, figures: List<StepFigures.Figure>, onOpen: (ShownPage) -> Unit) {
    val label = " ${stringResource(R.string.guide_on_this_car)} "
    val sentences = remember(step, label) { NoteText.sentences(step.substringBefore(label)) }
    val own = step.substringAfter(label, "")
    val accent = Accent.SAGE.colors
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(14.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(accent.container), Alignment.Center) {
                Text(number.toString(), color = accent.ink, style = MaterialTheme.typography.titleSmall)
            }
            Text(bold(sentences.first()), Modifier.weight(1f).padding(top = 2.dp), fontWeight = FontWeight.SemiBold)
            Icon(painterResource(StepAction.of(sentences.first()).icon), contentDescription = null, Modifier.size(24.dp), tint = accent.strong)
        }
        sentences.drop(1).forEach { Bullet(it) }
        if (own.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(accent.container).padding(10.dp), Arrangement.spacedBy(4.dp)) {
                Text(label.trim(), color = accent.ink, style = MaterialTheme.typography.titleSmall)
                NoteText.sentences(own).forEach { Text(bold(it), color = accent.ink) }
            }
        }
        figures.forEach { ManualDrawing(it, onOpen) }
        schematic?.let { SchematicView(it) }
    }
}

/** A drawing cut out of a page of the owner's manual. A tap opens the whole page. */
@Composable
private fun ManualDrawing(figure: StepFigures.Figure, onOpen: (ShownPage) -> Unit) {
    val caption = figure.page.caption(LocalResources.current) + if (figure.marked.isEmpty()) "" else " · ${figure.marked.joinToString(", ")}"
    Column(Modifier.fillMaxWidth().clickable { onOpen(figure.page) }, Arrangement.spacedBy(4.dp)) {
        Image(
            figure.bitmap.asImageBitmap(), contentDescription = null,
            Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(MaterialTheme.shapes.small).background(Color.White).padding(4.dp),
            contentScale = ContentScale.Fit,
        )
        Text("[${figure.page.position}] $caption", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A principle drawing with what its numbers mean. */
@Composable
private fun SchematicView(schematic: StepSchematic) {
    val drawer = remember { SchematicDrawer() }
    val drawing = schematic.drawing
    val shape = MaterialTheme.shapes.small
    val words = schematic.words
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Text(words.title, style = MaterialTheme.typography.titleSmall)
        Canvas(
            Modifier.fillMaxWidth().clip(shape).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).padding(8.dp)
                .aspectRatio(Schematic.WIDTH / drawing.height).semantics { contentDescription = words.title },
        ) {
            drawIntoCanvas { canvas -> drawer.draw(canvas.nativeCanvas, drawing, 0f, 0f, size.width) }
        }
        words.legend.forEach { (number, text) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.padding(top = 1.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface), Alignment.Center) {
                    Text(number, color = MaterialTheme.colorScheme.surface, style = MaterialTheme.typography.labelMedium)
                }
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        words.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.schematic_origin), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
