package com.carangels.app.ui.car

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.CarArea
import com.carangels.app.data.PointLevel
import com.carangels.app.explain
import com.carangels.app.state.AreaState
import com.carangels.app.state.Fact
import com.carangels.app.state.Point
import com.carangels.app.state.PointText
import com.carangels.app.state.overall
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.car.service.FormDialog
import com.carangels.app.ui.car.state.CarSchema
import com.carangels.app.ui.car.state.LevelLabel
import com.carangels.app.ui.car.state.accent
import com.carangels.app.ui.car.state.color
import com.carangels.app.ui.car.state.icon
import com.carangels.app.ui.theme.Accent
import java.time.Instant
import java.time.ZoneId
import com.carangels.app.ui.car.service.shown

/** How the whole car is, section by section, from everything the app knows and what the owner adds. */
@Composable
fun StateTab(viewModel: StateViewModel, onOpenModels: () -> Unit) {
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val condition = state.condition
    val resources = LocalResources.current
    val text = remember(resources, state.car.unit) { PointText(resources, state.car.unit) }
    var area by rememberSaveable { mutableStateOf<CarArea?>(null) }
    var editing by remember { mutableStateOf<Point?>(null) }
    var adding by rememberSaveable { mutableStateOf<CarArea?>(null) }
    val edit = { point: Point -> editing = point }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp), Arrangement.spacedBy(16.dp)) {
            Overall(state)
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                    CarSchema(condition, area) { area = if (area == it) null else it }
                    Text(stringResource(R.string.state_tap), Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            condition.areas.find { it.area == area }?.let { AreaCard(it, text, edit, onAdd = { adding = it.area }) }

            if (condition.open.isNotEmpty()) Panel(R.string.state_first) {
                condition.open.take(MAX_FIRST).forEach { PointRow(it, text, edit, showArea = true) }
                val more = condition.open.size - MAX_FIRST
                if (more > 0) Text(pluralStringResource(R.plurals.state_more, more, more), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Summary(viewModel, state, onOpenModels)

            Text(stringResource(R.string.state_sections), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            condition.areas.filter { it.area != area }.forEach { AreaCard(it, text, edit, onAdd = { adding = it.area }) }
            if (state.hidden.isNotEmpty()) Panel(R.string.state_hidden) {
                state.hidden.forEach { point ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(point.text, Modifier.weight(1f))
                        TextButton({ viewModel.restore(point) }) { Text(stringResource(R.string.state_restore)) }
                    }
                }
            }
            Text(stringResource(R.string.state_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    adding?.let { chosen -> PointForm(null, chosen, PointLevel.WATCH, "", onSave = viewModel::add, onDismiss = { adding = null }) }
    editing?.let { point ->
        PointForm(
            text.reason(point), point.area, point.level, text.title(point),
            onSave = { newArea, level, words -> viewModel.change(point, newArea, level, words) },
            onDismiss = { editing = null },
            onRemove = { viewModel.remove(point, text.title(point)) },
            onRestore = point.own?.takeIf { point.fact != Fact.Own }?.let { own -> { viewModel.restore(own) } },
        )
    }
}

private const val MAX_FIRST = 6

@Composable
private fun Overall(state: StateViewModel.State) {
    val condition = state.condition
    val accent = when (condition.level) {
        PointLevel.URGENT -> Accent.ROSE
        PointLevel.ACT -> Accent.PEACH
        PointLevel.WATCH -> Accent.BUTTER
        PointLevel.GOOD -> Accent.SAGE
        PointLevel.UNKNOWN -> Accent.SKY
    }.colors
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(accent.container, accent.ink)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Icon(painterResource(condition.level.icon), contentDescription = null, Modifier.size(44.dp), tint = accent.ink)
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(condition.level.overall),
                    style = MaterialTheme.typography.titleLarge,
                )
                val counts = PointLevel.entries.reversed().mapNotNull { level -> condition.points.count { it.level == level }.takeIf { it > 0 }?.let { "$it × ${stringResource(level.label)}" } }
                if (counts.isNotEmpty()) Text(counts.joinToString(" · ") { it.replace(' ', '\u00A0') }, style = MaterialTheme.typography.bodyMedium)
                val silent = condition.areas.filter { it.level == PointLevel.UNKNOWN && it.area != CarArea.GENERAL }.map { stringResource(it.area.label) }
                if (silent.isNotEmpty() && condition.level != PointLevel.UNKNOWN) Text(stringResource(R.string.state_silent, silent.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Summary(viewModel: StateViewModel, state: StateViewModel.State, onOpenModels: () -> Unit) {
    val modelReady by viewModel.modelReady.collectAsStateWithLifecycle()
    Panel(R.string.state_summary) {
        val report = state.report
        if (report != null) {
            AnswerView(report.text)
            Text(
                stringResource(if (state.upToDate) R.string.state_written else R.string.state_outdated, Instant.ofEpochMilli(report.writtenAt).atZone(ZoneId.systemDefault()).toLocalDate().shown()),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.upToDate) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        } else {
            Text(stringResource(R.string.state_summary_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        viewModel.problem?.let { Text(explain(it), color = MaterialTheme.colorScheme.error) }
        when {
            viewModel.writing -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(viewModel::stop) { Text(stringResource(R.string.assistant_stop)) }
            }
            !modelReady -> {
                Text(stringResource(R.string.state_needs_model))
                OutlinedButton(onOpenModels) { Text(stringResource(R.string.assistant_open_engine)) }
            }
            report == null || !state.upToDate -> Button(viewModel::write, Modifier.fillMaxWidth(), enabled = state.condition.points.isNotEmpty()) {
                Text(stringResource(if (report == null) R.string.state_write else R.string.state_write_again))
            }
            else -> OutlinedButton(viewModel::write, Modifier.fillMaxWidth()) { Text(stringResource(R.string.state_write_again)) }
        }
    }
}

@Composable
private fun AreaCard(state: AreaState, text: PointText, onEdit: (Point) -> Unit, onAdd: () -> Unit) {
    var all by rememberSaveable(state.area) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                IconBadge(state.area.icon, state.area.accent)
                Text(stringResource(state.area.label), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                LevelLabel(state.level)
            }
            val (open, rest) = state.points.partition { it.level > PointLevel.GOOD }
            open.forEach { PointRow(it, text, onEdit) }
            val shown = if (all || rest.size <= 2) rest else rest.take(1)
            shown.forEach { PointRow(it, text, onEdit) }
            if (state.points.isEmpty()) Text(stringResource(R.string.state_nothing), color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onAdd) { Text(stringResource(R.string.state_add)) }
                val left = rest.size - shown.size
                if (left > 0) TextButton({ all = true }) { Text(pluralStringResource(R.plurals.state_more, left, left)) }
            }
        }
    }
}

@Composable
private fun PointRow(point: Point, text: PointText, onEdit: (Point) -> Unit, showArea: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.state_change)) { onEdit(point) }.padding(vertical = 2.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(point.level.icon), stringResource(point.level.label), Modifier.padding(top = 2.dp).size(20.dp), tint = point.level.color)
        Column(Modifier.weight(1f)) {
            Text(text.title(point))
            val reason = text.reason(point)
            Text(
                if (showArea) "${stringResource(point.area.label)} · $reason" else reason,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** @param reason what the app knows about a point that is there already */
@Composable
private fun PointForm(
    reason: String?, area: CarArea, level: PointLevel, words: String, onSave: (CarArea, PointLevel, String) -> Unit, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null, onRestore: (() -> Unit)? = null,
) {
    var text by rememberSaveable { mutableStateOf(words) }
    var chosenLevel by rememberSaveable { mutableStateOf(level) }
    var chosenArea by rememberSaveable { mutableStateOf(area) }
    FormDialog(
        stringResource(if (reason == null) R.string.state_add else R.string.state_change), text.isNotBlank(),
        onSave = { onSave(chosenArea, chosenLevel, text.trim()) }, onDismiss = onDismiss,
    ) {
        reason?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.state_point)) }, placeholder = { Text(stringResource(R.string.state_point_hint)) })
        Text(stringResource(R.string.state_level), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PointLevel.entries.reversed().forEach {
                FilterChip(
                    chosenLevel == it, { chosenLevel = it }, { Text(stringResource(it.label)) },
                    leadingIcon = { Icon(painterResource(it.icon), contentDescription = null, Modifier.size(18.dp), tint = it.color) },
                )
            }
        }
        Text(stringResource(R.string.state_section), style = MaterialTheme.typography.titleSmall)
        AreaChips(chosenArea) { chosenArea = it }
        onRestore?.let { TextButton({ onDismiss(); it() }) { Text(stringResource(R.string.state_restore)) } }
        onRemove?.let { TextButton({ onDismiss(); it() }) { Text(stringResource(R.string.state_remove), color = MaterialTheme.colorScheme.error) } }
    }
}

/** The sections of the car to choose from. */
@Composable
fun AreaChips(chosen: CarArea, onChoose: (CarArea) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CarArea.entries.forEach { FilterChip(chosen == it, { onChoose(it) }, { Text(stringResource(it.label)) }) }
    }
}
