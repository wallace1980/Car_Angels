package com.carangels.app.ui.car

import com.carangels.app.ui.MenuAction
import com.carangels.app.ui.MoreMenu
import androidx.annotation.DrawableRes
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.text.style.TextOverflow
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.car.service.Dial
import com.carangels.app.ui.car.service.color
import com.carangels.app.ui.theme.Accent
import java.text.NumberFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.HomeCountry
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.InspectionResult
import com.carangels.app.data.InspectionWithFaults
import com.carangels.app.data.OdometerReading
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.data.ServiceWithRecords
import com.carangels.app.explain
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.carangels.app.data.Note
import com.carangels.app.guide.ServiceNotes
import com.carangels.app.service.ServicePlan
import com.carangels.app.service.Due
import com.carangels.app.service.FindStep
import com.carangels.app.service.DueState
import com.carangels.app.service.InspectionRules
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.PageViewer
import com.carangels.app.ui.car.service.FaultChart
import com.carangels.app.ui.car.service.FoundForm
import com.carangels.app.ui.car.service.InspectionForm
import com.carangels.app.ui.car.service.Meter
import com.carangels.app.ui.car.service.OdometerChart
import com.carangels.app.ui.car.service.OdometerForm
import com.carangels.app.ui.car.service.RecordForm
import com.carangels.app.ui.car.service.ServiceForm
import com.carangels.app.ui.car.service.StateColors
import com.carangels.app.ui.car.service.StateLabel
import com.carangels.app.ui.car.service.TimetableView
import com.carangels.app.ui.car.service.intervalText
import com.carangels.app.ui.car.service.label
import com.carangels.app.ui.car.service.shown
import com.carangels.app.ui.car.service.shownMonth
import com.carangels.app.ui.openLink
import java.time.LocalDate

/** Follows what the car needs: regular services and the official inspection. */
@Composable
fun ServiceTab(viewModel: ServiceViewModel, onEditCar: () -> Unit, onOpenModels: () -> Unit) {
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        val pages = listOf(R.string.service_tab_overview, R.string.service_tab_services, R.string.service_tab_inspection)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            pages.forEachIndexed { index, title ->
                SegmentedButton(tab == index, { tab = index }, SegmentedButtonDefaults.itemShape(index, pages.size), icon = {}) {
                    Text(stringResource(title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberSaveable(tab, saver = ScrollState.Saver) { ScrollState(0) }).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 640.dp), Arrangement.spacedBy(16.dp)) {
                when (tab) {
                    0 -> Overview(viewModel, state, onServices = { tab = 1 }, onInspection = { tab = 2 })
                    1 -> Services(viewModel, state, onOpenModels)
                    else -> Inspections(viewModel, state, onEditCar)
                }
            }
        }
    }
}

// Overview

@Composable
private fun Overview(viewModel: ServiceViewModel, state: ServiceViewModel.State, onServices: () -> Unit, onInspection: () -> Unit) {
    val unit = state.car.unit
    var updating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<OdometerReading?>(null) }
    val inspection = stringResource(R.string.inspection_generic)

    NextServiceDial(state.plan.filter { it.state != DueState.NEVER_LOGGED }, unit, onServices)
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        Tile(R.drawable.ic_speed, Accent.SKY, R.string.edit_mileage, state.car.odometerKm?.let { unit.format(it) } ?: "–", stringResource(R.string.odometer_update)) { updating = true }
        val overdue = state.plan.count { it.state == DueState.OVERDUE }
        Tile(R.drawable.ic_event, if (overdue > 0) Accent.ROSE else Accent.SAGE, R.string.overview_overdue, overdue.toString(), stringResource(R.string.overview_see_services), onServices)
    }
    InspectionTile(state, onInspection)

    val known = state.plan.filter { it.state != DueState.NEVER_LOGGED }
    Panel(R.string.overview_next) {
        if (known.isEmpty()) {
            Text(
                stringResource(if (state.plan.isEmpty()) R.string.overview_no_services else R.string.overview_none_logged),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onServices) { Text(stringResource(R.string.overview_see_services)) }
        }
        known.take(5).forEach { due ->
            Column(Modifier.fillMaxWidth().clickable(onClick = onServices), Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(due.service.item.title, Modifier.weight(1f))
                    StateLabel(due.state)
                }
                Meter(due.state, due.used)
                Text(dueText(due, unit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Panel(R.string.overview_odometer) {
        if (state.readings.size < 2) {
            Text(stringResource(R.string.overview_odometer_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val next = state.plan.filter { it.kmLeft != null && it.kmLeft >= 0 }.minByOrNull { checkNotNull(it.kmLeft) }
            OdometerChart(
                state.readings, unit,
                dueAt = next?.let { it.service.item.title to checkNotNull(state.car.odometerKm) + checkNotNull(it.kmLeft) },
                events = { day -> events(state, day, inspection).joinToString().ifEmpty { null } },
            )
        }
        state.kmPerYear?.let {
            Text(stringResource(R.string.overview_per_year, unit.formatRounded(it)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (state.readings.isNotEmpty()) {
        Panel(R.string.overview_history) {
            // Days without an odometer reading count too.
            val days = (state.readings.map { it.readOn } + state.plan.flatMap { it.service.records }.map { it.doneOn } +
                state.inspections.map { it.inspection.inspectedOn }).distinct().sortedDescending()
            days.take(20).forEach { day ->
                val reading = state.readings.find { it.readOn == day }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.4f)) {
                        Text(day.shown(), style = MaterialTheme.typography.bodyMedium)
                        reading?.let {
                            Text(unit.format(it.km), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(events(state, day, inspection).joinToString("\n").ifEmpty { stringResource(R.string.overview_reading) }, Modifier.weight(0.6f))
                    if (reading != null) {
                        IconButton({ deleting = reading }) { Icon(Icons.Default.Delete, stringResource(R.string.reading_delete, day.shown())) }
                    }
                }
            }
        }
    }

    deleting?.let {
        ConfirmDelete(
            stringResource(R.string.reading_delete_title), stringResource(R.string.reading_delete_body, unit.format(it.km), it.readOn.shown()),
            onConfirm = { viewModel.deleteReading(it) }, onDismiss = { deleting = null },
        )
    }
    if (updating) OdometerForm(unit, state.car.odometerKm, viewModel::addReading, onDismiss = { updating = false })
}

/** The service that comes first, as an instrument in the car would show it. */
@Composable
private fun NextServiceDial(known: List<Due>, unit: DistanceUnit, onClick: () -> Unit) {
    val next = known.maxByOrNull { it.used } ?: return
    val accent = when (next.state) {
        DueState.OVERDUE -> Accent.ROSE
        DueState.SOON -> Accent.BUTTER
        else -> Accent.SAGE
    }.colors
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(accent.container, accent.ink)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Dial(next.used, next.state.color, NumberFormat.getPercentInstance().format(next.used.toDouble()))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.overview_first), style = MaterialTheme.typography.bodyMedium)
                Text(next.service.item.title, style = MaterialTheme.typography.titleLarge)
                StateLabel(next.state)
                Text(dueText(next, unit), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** @param inspection what an official inspection is called in general */
private fun events(state: ServiceViewModel.State, day: LocalDate, inspection: String): List<String> =
    state.plan.filter { due -> due.service.records.any { it.doneOn == day } }.map { it.service.item.title } +
        state.inspections.filter { it.inspection.inspectedOn == day }.map { state.rule?.name ?: inspection }

@Composable
private fun InspectionTile(state: ServiceViewModel.State, onClick: () -> Unit) {
    val today = LocalDate.now()
    val last = state.inspections.firstOrNull()
    val next = state.nextInspection
    val alarm = last?.inspection?.result == InspectionResult.FAILED || (next != null && next.isBefore(today))
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconBadge(R.drawable.ic_checklist, Accent.LAVENDER)
            Column(Modifier.weight(1f)) {
                Text(state.rule?.name ?: stringResource(R.string.inspection_generic), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(inspectionStatus(state, today), style = MaterialTheme.typography.titleMedium)
                val open = last?.faults.orEmpty().count { !it.fixed }
                if (open > 0) Text(pluralStringResource(R.plurals.inspection_open_faults, open, open))
            }
            if (alarm) Icon(Icons.Default.Warning, contentDescription = null, tint = StateColors.critical)
        }
    }
}

@Composable
private fun inspectionStatus(state: ServiceViewModel.State, today: LocalDate): String {
    val next = state.nextInspection
    return when {
        state.inspections.firstOrNull()?.inspection?.result == InspectionResult.FAILED -> stringResource(R.string.inspection_retest)
        next != null && next.isBefore(today) -> stringResource(R.string.inspection_expired, next.shown())
        next != null -> stringResource(R.string.inspection_due, next.shown())
        state.rule?.exempt == true -> stringResource(R.string.inspection_exempt)
        state.car.country == null -> stringResource(R.string.inspection_set_country)
        else -> stringResource(R.string.inspection_unknown)
    }
}

@Composable
private fun RowScope.Tile(@DrawableRes icon: Int, accent: Accent, @StringRes label: Int, value: String, action: String, onClick: () -> Unit) {
    Card(Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp)) {
            IconBadge(icon, accent, Modifier.padding(bottom = 10.dp))
            Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall)
        }
        TextButton(onClick, Modifier.padding(start = 4.dp)) { Text(action) }
    }
}

@Composable
fun Panel(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

// Services

@Composable
private fun Services(viewModel: ServiceViewModel, state: ServiceViewModel.State, onOpenModels: () -> Unit) {
    val unit = state.car.unit
    val modelReady by viewModel.modelReady.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ServiceItem?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var logging by remember { mutableStateOf<ServiceItem?>(null) }
    var deleting by remember { mutableStateOf<ServiceItem?>(null) }
    var viewing by remember { mutableStateOf<ServiceWithRecords?>(null) }
    var removing by remember { mutableStateOf<ServiceRecord?>(null) }
    var note by remember { mutableStateOf<Note?>(null) }
    var needsModel by remember { mutableStateOf(false) }
    val noteStates by viewModel.noteStates.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun writeNote(item: ServiceItem) = if (modelReady) viewModel.writeNote(item) else needsModel = true

    /** The note of a service on a tap. When there is none, it is written first. */
    fun openNote(service: ServiceWithRecords) {
        if (service.note != null) note = service.note else if (noteStates[service.item.id].let { it == null || it is ServiceNotes.State.Failed }) writeNote(service.item)
    }

    // A note opens as soon as it is written, when the owner still waits for it here.
    val awaited = viewModel.awaited
    val written = awaited?.let { (id, before) -> state.plan.find { it.service.item.id == id }?.service?.note?.takeIf { it.id != before } }
    LaunchedEffect(written?.id) {
        if (written != null) {
            note = written
            viewModel.awaited = null
        }
    }
    DisposableEffect(Unit) { onDispose { viewModel.awaited = null } }

    Panel(R.string.find_title) {
        Text(stringResource(R.string.find_body))
        val search = viewModel.search
        if (!modelReady) {
            Text(stringResource(R.string.find_no_model))
            OutlinedButton(onOpenModels) { Text(stringResource(R.string.assistant_open_engine)) }
        } else if (search is ServiceViewModel.Search.Running) {
            val step = search.step
            if (step is FindStep.Reading) LinearProgressIndicator({ (step.page - 0.5f) / step.pages }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                when (step) {
                    FindStep.Choosing -> stringResource(R.string.find_looking)
                    is FindStep.Reading -> stringResource(R.string.find_reading, step.page, step.pages, step.source)
                    is FindStep.Missing -> stringResource(R.string.find_missing, stringResource(step.job.title))
                    FindStep.SearchingWeb -> stringResource(R.string.web_searching)
                    FindStep.Translating -> stringResource(R.string.find_ordering)
                },
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            TextButton(viewModel::closeSearch) { Text(stringResource(R.string.assistant_stop)) }
        } else {
            Row(
                Modifier.fillMaxWidth().toggleable(viewModel.useWeb, role = Role.Switch) { viewModel.useWeb = it },
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.find_with_web), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.find_with_web_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(viewModel.useWeb, onCheckedChange = null)
            }
            Button(viewModel::find, Modifier.fillMaxWidth()) { Text(stringResource(R.string.find_build)) }
        }
        OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.service_add)) }
    }

    if (state.plan.isNotEmpty()) {
        TimetablePanel(state, onOpen = ::openNote)
        Panel(R.string.diy_title) {
            val ready = state.plan.count { it.service.note != null }
            Text(stringResource(R.string.diy_body, ready, state.plan.size))
            LinearProgressIndicator({ ready.toFloat() / state.plan.size }, Modifier.fillMaxWidth())
            val waiting = state.plan.any { it.service.note == null && noteStates[it.service.item.id].let { state -> state == null || state is ServiceNotes.State.Failed } }
            if (waiting) OutlinedButton({ if (modelReady) viewModel.writeMissingNotes() else needsModel = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.diy_all)) }
        }
    }

    val ordered = ServicePlan.byImportance(state.plan)
    val essentials = ordered.count { ServicePlan.isEssential(it.service.item.title) }
    ordered.forEachIndexed { index, due ->
        val item = due.service.item
        // One heading is enough when all services are of one kind.
        if (index == 0 && essentials > 0) GroupTitle(R.string.service_group_essential) else if (index == essentials && index > 0) GroupTitle(R.string.service_group_other)
        Card(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(if (due.service.note != null) R.string.diy_open else R.string.diy_write)) { openNote(due.service) }, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
            Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    val last = due.service.last
                    MoreMenu(
                        item.title,
                        listOfNotNull(
                            MenuAction(stringResource(R.string.service_edit)) { editing = item },
                            MenuAction(stringResource(R.string.diy_again)) { writeNote(item) }.takeIf { due.service.note != null && noteStates[item.id] == null },
                            when {
                                due.service.document != null -> MenuAction(stringResource(R.string.service_source_page, item.page ?: 1)) { viewing = due.service }
                                item.url != null -> MenuAction(stringResource(R.string.service_source_web)) { context.openLink(item.url) }
                                else -> null
                            },
                            last?.let { MenuAction(stringResource(R.string.service_remove_last)) { removing = it } },
                            MenuAction(stringResource(R.string.delete)) { deleting = item },
                        ),
                    )
                }
                Text(intervalText(item.everyKm, item.everyMonths, unit))
                if (item.usual) Text(stringResource(R.string.service_usual), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StateLabel(due.state)
                if (due.state != DueState.NEVER_LOGGED) Meter(due.state, due.used)
                Text(dueText(due, unit), color = MaterialTheme.colorScheme.onSurfaceVariant)
                due.service.last?.let { last ->
                    Text(
                        listOfNotNull(stringResource(R.string.service_last, last.doneOn.shown()), last.odometerKm?.let(unit::format), last.note.ifBlank { null }).joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                NoteProgress(noteStates[item.id], onStop = { viewModel.stopNote(item) })
                FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (noteStates[item.id].let { it == null || it is ServiceNotes.State.Failed }) {
                        FilledTonalButton({ openNote(due.service) }) {
                            Icon(painterResource(R.drawable.ic_handyman), contentDescription = null, Modifier.padding(end = 8.dp).size(18.dp))
                            Text(stringResource(if (due.service.note != null) R.string.diy_open else R.string.diy_write))
                        }
                    }
                    OutlinedButton({ logging = item }) { Text(stringResource(R.string.service_done)) }
                }
            }
        }
    }

    when (val search = viewModel.search) {
        is ServiceViewModel.Search.Found ->
            if (search.result.services.isEmpty()) {
                val reason = search.result.webFailed?.let { "\n\n" + stringResource(R.string.found_web_failed, explain(it)) }.orEmpty()
                Message(R.string.find_nothing_title, stringResource(R.string.find_nothing_body) + reason, viewModel::closeSearch)
            } else {
                FoundForm(search.result, unit, viewModel::keep, viewModel::closeSearchIfShown)
            }
        is ServiceViewModel.Search.Failed ->
            Message(R.string.find_failed_title, stringResource(R.string.find_failed_body, explain(search.reason)), viewModel::closeSearch)
        else -> Unit
    }
    if (adding) ServiceForm(null, unit, viewModel::save, onDismiss = { adding = false })
    editing?.let { ServiceForm(it, unit, viewModel::save, onDismiss = { editing = null }) }
    logging?.let { RecordForm(it, unit, state.car.odometerKm, viewModel::addRecord, onDismiss = { logging = null }) }
    deleting?.let {
        ConfirmDelete(
            stringResource(R.string.models_delete_title, it.title), stringResource(R.string.service_delete_body),
            onConfirm = { viewModel.delete(it) }, onDismiss = { deleting = null },
        )
    }
    removing?.let {
        ConfirmDelete(
            stringResource(R.string.service_remove_title), stringResource(R.string.service_remove_body, it.doneOn.shown()),
            onConfirm = { viewModel.deleteRecord(it) }, onDismiss = { removing = null },
        )
    }
    note?.let {
        PageViewer(
            pictures = viewModel.pictures,
            viewed = it.viewed(viewModel.noteFile(it)),
            startPage = 1,
            onOpenFile = { context.open(it, viewModel.noteFile(it)) },
            onClose = { note = null },
        )
    }
    if (needsModel) {
        AlertDialog(
            onDismissRequest = { needsModel = false },
            title = { Text(stringResource(R.string.diy_no_model_title)) },
            text = { Text(stringResource(R.string.diy_no_model_body)) },
            confirmButton = { TextButton({ needsModel = false; onOpenModels() }) { Text(stringResource(R.string.assistant_open_engine)) } },
            dismissButton = { TextButton({ needsModel = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    viewing?.let { service ->
        val document = service.document ?: return@let
        PageViewer(
            pictures = viewModel.pictures,
            viewed = document.viewed(viewModel.file(document)),
            startPage = service.item.page ?: 1,
            onOpenFile = { context.open(document, viewModel.file(document)) },
            onClose = { viewing = null },
        )
    }
}

@Composable
private fun GroupTitle(@StringRes title: Int) {
    Text(stringResource(title), Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

/** What the note of a service is doing, while it is being written or after it failed. */
@Composable
private fun NoteProgress(state: ServiceNotes.State?, onStop: () -> Unit) {
    when (state) {
        null -> Unit
        is ServiceNotes.State.Failed -> Text(stringResource(R.string.diy_failed, explain(state.reason)), color = MaterialTheme.colorScheme.error)
        else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                if (state is ServiceNotes.State.Writing) {
                    Text(stringResource(R.string.diy_writing, (state.done + 1).coerceAtMost(state.all), state.all), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator({ (state.done + 0.5f) / (state.all + 0.5f) }, Modifier.fillMaxWidth())
                } else {
                    Text(stringResource(R.string.diy_waiting), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            TextButton(onStop) { Text(stringResource(R.string.assistant_stop)) }
        }
    }
}

/** All coming services in one table, by distance or by date. */
@Composable
private fun TimetablePanel(state: ServiceViewModel.State, onOpen: (ServiceWithRecords) -> Unit) {
    var byDate by rememberSaveable { mutableStateOf(false) }
    val table = (if (byDate) state.byDate else state.byDistance) ?: state.byDate ?: state.byDistance
    Panel(R.string.timetable_title) {
        if (state.byDistance != null && state.byDate != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!byDate, { byDate = false }, label = { Text(stringResource(R.string.timetable_by_distance)) })
                FilterChip(byDate, { byDate = true }, label = { Text(stringResource(R.string.timetable_by_date)) })
            }
        }
        if (table != null) {
            TimetableView(table, state.car.unit, onOpen)
            Text(stringResource(R.string.timetable_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.car.odometerKm == null) Text(stringResource(R.string.timetable_needs_odometer), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Message(@StringRes title: Int, body: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(body) },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
private fun dueText(due: Due, unit: DistanceUnit): String {
    if (due.state == DueState.NEVER_LOGGED) return stringResource(R.string.due_never_body)
    val today = LocalDate.now()
    val overdue = due.state == DueState.OVERDUE
    return listOfNotNull(
        // Once overdue, only what has run out matters.
        due.kmLeft?.let {
            if (it < 0) stringResource(R.string.due_over, unit.format(-it)) else if (!overdue || it == 0) stringResource(R.string.due_in, unit.format(it)) else null
        },
        due.date?.let { if (!it.isAfter(today)) stringResource(R.string.due_was, it.shown()) else if (!overdue) stringResource(R.string.due_by, it.shown()) else null },
        due.expected?.takeIf { !overdue && it != due.date && it.isAfter(today) }?.let { stringResource(R.string.due_expected, it.shownMonth()) },
    ).joinToString(". ")
}

// Inspection

@Composable
private fun Inspections(viewModel: ServiceViewModel, state: ServiceViewModel.State, onEditCar: () -> Unit) {
    val car = state.car
    val rule = state.rule
    val context = LocalContext.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Inspection?>(null) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
            if (car.country == null) {
                Text(stringResource(R.string.inspection_no_country), style = MaterialTheme.typography.titleMedium)
                Button(onEditCar) { Text(stringResource(R.string.inspection_set_country)) }
            } else {
                Text(rule?.name ?: stringResource(R.string.inspection_generic), style = MaterialTheme.typography.titleLarge)
                Text(HomeCountry.name(car.country), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(inspectionStatus(state, LocalDate.now()), style = MaterialTheme.typography.titleMedium)
                when {
                    rule == null -> Text(stringResource(R.string.inspection_no_rule))
                    rule.exempt -> Text(stringResource(R.string.inspection_rule_exempt))
                    rule.years != null -> Text(pluralStringResource(R.plurals.inspection_rule_years, rule.years, rule.years))
                }
                rule?.note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(
                Modifier.fillMaxWidth().clickable { viewModel.setHistoric(!car.historic) },
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.inspection_historic), Modifier.weight(1f))
                Switch(car.historic, viewModel::setHistoric)
            }
            rule?.source?.let { source ->
                TextButton({ context.openLink(source) }) { Text(stringResource(R.string.inspection_source, InspectionRules.CHECKED)) }
            }
        }
    }
    Button({ adding = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.inspection_add)) }

    if (state.inspections.size >= 2 && state.inspections.any { it.faults.isNotEmpty() }) {
        Panel(R.string.inspection_chart) { FaultChart(state.inspections) }
    }
    state.inspections.forEach { InspectionCard(it, car.unit, viewModel::setFixed) { deleting = it.inspection } }

    if (adding) InspectionForm(rule, car.unit, car.odometerKm, viewModel::addInspection, onDismiss = { adding = false })
    deleting?.let {
        ConfirmDelete(
            stringResource(R.string.inspection_delete_title), stringResource(R.string.inspection_delete_body, it.inspectedOn.shown()),
            onConfirm = { viewModel.deleteInspection(it) }, onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun InspectionCard(inspection: InspectionWithFaults, unit: DistanceUnit, onFixed: (InspectionFault, Boolean) -> Unit, onDelete: () -> Unit) {
    val passed = inspection.inspection.result == InspectionResult.PASSED
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (passed) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (passed) StateColors.good else StateColors.critical,
                )
                Column(Modifier.weight(1f)) {
                    Text(inspection.inspection.inspectedOn.shown(), style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(stringResource(inspection.inspection.result.label), inspection.inspection.odometerKm?.let(unit::format)).joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                IconButton(onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.inspection_delete)) }
            }
            if (inspection.faults.isEmpty()) {
                Text(stringResource(R.string.fault_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                HorizontalDivider(Modifier.padding(end = 8.dp))
                if (inspection.faults.any { !it.fixed }) Text(stringResource(R.string.fault_tick), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            inspection.faults.sortedByDescending { it.level }.forEach { fault ->
                Row(Modifier.fillMaxWidth().clickable { onFixed(fault, !fault.fixed) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(fault.fixed, { onFixed(fault, it) })
                    Column {
                        Text(fault.description, textDecoration = if (fault.fixed) TextDecoration.LineThrough else null)
                        Text(stringResource(fault.level.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
