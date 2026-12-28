package com.carangels.app.ui.car.service

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.FaultLevel
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.InspectionResult
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.explain
import com.carangels.app.service.FoundService
import com.carangels.app.service.FoundServices
import com.carangels.app.service.InspectionRule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
private fun FormDialog(
    title: String,
    canSave: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    @StringRes save: Int = R.string.save,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), content = content)
        },
        confirmButton = { TextButton({ onDismiss(); onSave() }, enabled = canSave) { Text(stringResource(save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NumberField(@StringRes label: Int, value: String, suffix: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter(Char::isDigit).take(7)) },
        modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        suffix = { Text(suffix) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(@StringRes label: Int, date: LocalDate?, allowFuture: Boolean, onChoose: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
        Text("${stringResource(label)}: ${date?.shown() ?: stringResource(R.string.date_choose)}")
    }
    if (!open) return
    val today = LocalDate.now()
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = (date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = 1900..today.year + 15,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || !dateOf(utcTimeMillis).isAfter(today)
        },
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({ open = false; picker.selectedDateMillis?.let { onChoose(dateOf(it)) } }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(picker, showModeToggle = true) }
}

/** The picker works with midnight in UTC, whatever the phone's time zone. */
private fun dateOf(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun OdometerForm(unit: DistanceUnit, currentKm: Int?, onSave: (LocalDate, Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(currentKm?.let(unit::fromKm)?.toString().orEmpty()) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    FormDialog(stringResource(R.string.odometer_update), value.isNotEmpty(), { onSave(date, unit.toKm(value.toInt())) }, onDismiss) {
        NumberField(R.string.edit_mileage, value, unit.symbol) { value = it }
        DateButton(R.string.date_read, date, allowFuture = false) { date = it }
    }
}

@Composable
fun ServiceForm(item: ServiceItem?, unit: DistanceUnit, onSave: (ServiceItem) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(item?.title.orEmpty()) }
    var distance by remember { mutableStateOf(item?.everyKm?.let(unit::fromKm)?.toString().orEmpty()) }
    var months by remember { mutableStateOf(item?.everyMonths?.toString().orEmpty()) }
    val every = distance.toIntOrNull()?.takeIf { it > 0 }
    val time = months.toIntOrNull()?.takeIf { it in 1..600 }
    FormDialog(
        title = stringResource(if (item == null) R.string.service_add else R.string.service_edit),
        canSave = title.isNotBlank() && (every != null || time != null),
        onSave = {
            onSave((item ?: ServiceItem(carId = "", title = "")).copy(title = title.trim(), everyKm = every?.let(unit::toKm), everyMonths = time))
        },
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.service_title)) }, singleLine = true)
        Text(stringResource(R.string.service_every))
        NumberField(R.string.service_distance, distance, unit.symbol) { distance = it }
        NumberField(R.string.service_time, months, stringResource(R.string.service_months)) { months = it }
    }
}

@Composable
fun RecordForm(item: ServiceItem, unit: DistanceUnit, currentKm: Int?, onSave: (ServiceRecord) -> Unit, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now()) }
    var distance by remember { mutableStateOf(currentKm?.let(unit::fromKm)?.toString().orEmpty()) }
    var note by remember { mutableStateOf("") }
    FormDialog(
        title = stringResource(R.string.service_done_title, item.title),
        // Without the odometer, a service that depends on distance could never be followed.
        canSave = item.everyKm == null || item.everyMonths != null || distance.isNotEmpty(),
        onSave = { onSave(ServiceRecord(itemId = item.id, doneOn = date, odometerKm = distance.toIntOrNull()?.let(unit::toKm), note = note.trim())) },
        onDismiss = onDismiss,
    ) {
        DateButton(R.string.date_done, date, allowFuture = false) { date = it }
        NumberField(R.string.odometer_then, distance, unit.symbol) { distance = it }
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.service_note)) })
    }
}

/** Shows what the assistant found as a small table, documents first. The owner chooses what goes into the timetable. */
@Composable
fun FoundForm(result: FoundServices, unit: DistanceUnit, onKeep: (List<FoundService>) -> Unit, onDismiss: () -> Unit) {
    val found = result.services
    // A web page can be about another model, so the owner picks those one by one, except the changes no car should miss.
    // Of the usual ones, not every car has a timing belt.
    val chosen = remember { mutableStateListOf(*found.filter { if (it.usual) it.job?.everyCar == true else it.url == null || it.job?.isChange == true }.toTypedArray()) }
    val (usual, sourced) = found.partition { it.usual }
    val (web, documents) = sourced.partition { it.url != null }
    FormDialog(stringResource(R.string.found_title), chosen.isNotEmpty(), { onKeep(chosen.toList()) }, onDismiss, R.string.found_keep) {
        Text(stringResource(R.string.found_body))
        result.webFailed?.let { Text(stringResource(R.string.found_web_failed, explain(it)), color = MaterialTheme.colorScheme.error) }
        for ((title, services) in listOf(R.string.found_documents to documents, R.string.found_web to web, R.string.found_usual to usual)) {
            if (services.isEmpty()) continue
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val all = services.all { it in chosen }
                TextButton({ if (all) chosen.removeAll(services) else chosen += services.filter { it !in chosen } }) {
                    Text(stringResource(if (all) R.string.found_none else R.string.found_all))
                }
            }
            if (services === usual) Text(stringResource(R.string.found_usual_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            services.forEach { service ->
                val toggle = { if (service in chosen) chosen.remove(service) else chosen.add(service); Unit }
                Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.Top) {
                    Checkbox(service in chosen, { toggle() })
                    Column(Modifier.weight(1f).padding(top = 12.dp)) {
                        Text(service.task.title, style = MaterialTheme.typography.titleSmall)
                        Text(intervalText(service.task.everyKm, service.task.everyMonths, unit), style = MaterialTheme.typography.bodyMedium)
                        if (!service.usual) Text(
                            listOfNotNull(
                                service.original,
                                if (service.page != null) stringResource(R.string.page_caption, service.source, service.page) else service.source,
                            ).joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InspectionForm(
    rule: InspectionRule?,
    unit: DistanceUnit,
    currentKm: Int?,
    onSave: (Inspection, List<InspectionFault>) -> Unit,
    onDismiss: () -> Unit,
) {
    var date by remember { mutableStateOf(LocalDate.now()) }
    var result by remember { mutableStateOf(InspectionResult.PASSED) }
    var validUntil by remember { mutableStateOf<LocalDate?>(null) }
    var distance by remember { mutableStateOf(currentKm?.let(unit::fromKm)?.toString().orEmpty()) }
    val faults = remember { mutableStateListOf<InspectionFault>() }
    var fault by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(FaultLevel.MINOR) }
    fun addFault() {
        if (fault.isNotBlank()) faults += InspectionFault(inspectionId = 0, description = fault.trim(), level = level)
        fault = ""
    }
    // Follows the rule until the owner enters the date from the certificate.
    val until = validUntil ?: rule?.years?.takeUnless { rule.exempt }?.let { date.plusYears(it.toLong()) }

    FormDialog(
        title = stringResource(R.string.inspection_add),
        canSave = true,
        onSave = {
            addFault() // Also keeps a fault that was typed but not added.
            onSave(
                Inspection(
                    carId = "", inspectedOn = date, odometerKm = distance.toIntOrNull()?.let(unit::toKm), result = result,
                    validUntil = until.takeIf { result == InspectionResult.PASSED },
                ),
                faults.toList(),
            )
        },
        onDismiss = onDismiss,
    ) {
        DateButton(R.string.date_inspected, date, allowFuture = false) { date = it }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            InspectionResult.entries.forEach {
                SegmentedButton(
                    selected = result == it,
                    onClick = { result = it },
                    shape = SegmentedButtonDefaults.itemShape(it.ordinal, InspectionResult.entries.size),
                    label = { Text(stringResource(it.label)) },
                )
            }
        }
        if (result == InspectionResult.PASSED) DateButton(R.string.date_valid, until, allowFuture = true) { validUntil = it }
        NumberField(R.string.odometer_then, distance, unit.symbol) { distance = it }
        Text(stringResource(R.string.fault_title), style = MaterialTheme.typography.titleMedium)
        faults.forEach { added ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${stringResource(added.level.label)}: ${added.description}", Modifier.weight(1f))
                IconButton({ faults -= added }) { Icon(Icons.Default.Close, stringResource(R.string.fault_remove, added.description)) }
            }
        }
        OutlinedTextField(
            fault, { fault = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.fault_describe)) }, placeholder = { Text(stringResource(R.string.fault_hint)) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FaultLevel.entries.forEach { FilterChip(level == it, { level = it }, { Text(stringResource(it.label)) }) }
        }
        OutlinedButton(::addFault, enabled = fault.isNotBlank()) { Text(stringResource(R.string.fault_add)) }
    }
}

val InspectionResult.label: Int
    get() = when (this) {
        InspectionResult.PASSED -> R.string.inspection_passed
        InspectionResult.FAILED -> R.string.inspection_failed
    }

/** For example "Every 5,000 mi or 12 months". */
@Composable
fun intervalText(everyKm: Int?, everyMonths: Int?, unit: DistanceUnit): String {
    val distance = everyKm?.let { unit.format(it) }
    val time = everyMonths?.let {
        if (it % 12 == 0) pluralStringResource(R.plurals.years, it / 12, it / 12) else pluralStringResource(R.plurals.months, it, it)
    }
    return if (distance != null && time != null) stringResource(R.string.service_interval_both, distance, time)
    else stringResource(R.string.service_interval, distance ?: time.orEmpty())
}
