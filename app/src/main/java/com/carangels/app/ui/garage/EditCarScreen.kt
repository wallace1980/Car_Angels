package com.carangels.app.ui.garage

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import androidx.annotation.ArrayRes
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.ai.EngineState
import com.carangels.app.data.CarLists
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.HomeCountry
import com.carangels.app.data.NewPhoto
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.explain
import com.carangels.app.service.FoundSpec
import com.carangels.app.service.FoundSpecs
import com.carangels.app.ui.LoadingProgress
import com.carangels.app.ui.theme.Accent
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.ConfirmDelete

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCarScreen(viewModel: EditCarViewModel, onDone: () -> Unit, onDeleted: () -> Unit, onOpenStore: () -> Unit, onOpenModels: () -> Unit) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onDone() }
    LaunchedEffect(viewModel.deleted) { if (viewModel.deleted) onDeleted() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val car = viewModel.car

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (viewModel.isNew) R.string.edit_title_new else R.string.edit_title_existing)) },
                navigationIcon = { BackButton(onDone) },
                actions = {
                    TextButton(viewModel::save, enabled = viewModel.canSave) { Text(stringResource(R.string.save)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A readable width on the inner screen of a foldable.
            Column(
                Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                viewModel.error?.let {
                    Text(stringResource(R.string.edit_failed, explain(it)), color = MaterialTheme.colorScheme.error)
                }
                PhotoPicker(viewModel)

                Field(stringResource(R.string.edit_name), car.name, hint = R.string.edit_name_hint) { viewModel.edit(car.copy(name = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ListField(stringResource(R.string.edit_make), car.make, CarLists.makes, Modifier.weight(1f)) { viewModel.edit(car.copy(make = it)) }
                    ListField(stringResource(R.string.edit_model), car.model, CarLists.models(car.make), Modifier.weight(1f)) { viewModel.edit(car.copy(model = it)) }
                }
                ListField(
                    stringResource(R.string.edit_year),
                    car.year?.toString().orEmpty(),
                    // Only the years in which this model was built.
                    CarLists.years(car.make, car.model)?.map(Int::toString).orEmpty(),
                    keyboard = KeyboardType.Number,
                ) { viewModel.edit(car.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull())) }
                CountryField(car.country, viewModel::chooseCountry)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(stringResource(R.string.edit_mileage), viewModel.odometer, Modifier.weight(1f), keyboard = KeyboardType.Number, onChange = viewModel::editOdometer)
                    SingleChoiceSegmentedButtonRow {
                        DistanceUnit.entries.forEach { unit ->
                            SegmentedButton(
                                selected = car.unit == unit,
                                onClick = { viewModel.chooseUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(unit.ordinal, DistanceUnit.entries.size),
                                icon = {},
                                label = { Text(unit.symbol) },
                            )
                        }
                    }
                }
                Field(stringResource(R.string.edit_engine), car.engine, hint = R.string.edit_engine_hint) { viewModel.edit(car.copy(engine = it)) }
                Field(
                    stringResource(R.string.edit_chassis),
                    car.chassisNumber,
                    capitalization = KeyboardCapitalization.Characters,
                ) { viewModel.edit(car.copy(chassisNumber = it)) }
                Field(
                    stringResource(R.string.edit_description),
                    car.description,
                    hint = R.string.edit_description_hint,
                    minLines = 3,
                ) { viewModel.edit(car.copy(description = it)) }

                Text(
                    stringResource(R.string.specs_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(stringResource(R.string.specs_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                FillPanel(viewModel, onOpenModels)
                SpecGroup.entries.forEach { SpecSection(it, viewModel) }

                if (!viewModel.isNew) {
                    TextButton(onClick = { confirmDelete = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.edit_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    viewModel.fullAt?.let { GarageFull(it, onOpenStore, viewModel::closeFull) }
    if (confirmDelete) {
        ConfirmDelete(
            title = stringResource(R.string.edit_delete_title, car.name),
            body = stringResource(R.string.edit_delete_body),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PhotoPicker(viewModel: EditCarViewModel) {
    val pickPhoto = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let { viewModel.usePhoto(NewPhoto.Own(it)) } }
    val chosen = viewModel.newPhoto
    val photo: Any? = when (chosen) {
        is NewPhoto.Own -> chosen.source
        is NewPhoto.Found -> chosen.photo.jpeg
        null -> viewModel.savedPhoto
    }
    val credit = when (chosen) {
        is NewPhoto.Own -> null
        is NewPhoto.Found -> chosen.photo.credit
        null -> viewModel.car.photoCredit
    }
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    CarPhoto(photo, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium))
    credit?.let { Text(stringResource(R.string.photo_credit, it), style = small, color = muted) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) {
            Text(stringResource(R.string.photo_own))
        }
        OutlinedButton(
            { viewModel.findPhotos() },
            Modifier.weight(1f),
            enabled = viewModel.car.make.isNotBlank() && viewModel.car.model.isNotBlank() && !viewModel.searching,
        ) { Text(stringResource(R.string.photo_find)) }
    }
    if (viewModel.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
    viewModel.searchMessage?.let {
        val text = when (it) {
            EditCarViewModel.SearchMessage.NOTHING -> R.string.photo_none
            EditCarViewModel.SearchMessage.BUSY -> R.string.photo_busy
            EditCarViewModel.SearchMessage.OFFLINE -> R.string.photo_offline
        }
        Text(stringResource(text), style = small)
    }
    if (viewModel.foundPhotos.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            viewModel.foundPhotos.forEachIndexed { index, found ->
                val selected = (chosen as? NewPhoto.Found)?.photo === found
                val shape = MaterialTheme.shapes.small
                CarPhoto(
                    found.jpeg,
                    Modifier
                        .size(width = 112.dp, height = 76.dp)
                        .clip(shape)
                        .then(if (selected) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shape) else Modifier)
                        .clickable(onClickLabel = stringResource(R.string.photo_choose, index + 1)) { viewModel.usePhoto(NewPhoto.Found(found)) },
                )
            }
        }
    }
    Text(stringResource(R.string.photo_note), style = small, color = muted)
}

/** A list of countries that narrows down while typing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryField(country: String?, onChoose: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var typed by remember(country) { mutableStateOf(country?.let { HomeCountry.name(it) }.orEmpty()) }
    val names = remember { HomeCountry.all().map { it to HomeCountry.name(it) } }
    val matches = if (country != null && typed == HomeCountry.name(country)) names else names.filter { it.second.contains(typed.trim(), ignoreCase = true) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            value = typed,
            onValueChange = { text ->
                typed = text
                open = true
                if (text.isBlank()) onChoose(null) else names.find { it.second.equals(text.trim(), ignoreCase = true) }?.let { onChoose(it.first) }
            },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            label = { Text(stringResource(R.string.edit_country)) },
            leadingIcon = country?.let { { Text(HomeCountry.flag(it), style = MaterialTheme.typography.titleLarge) } },
            supportingText = { Text(stringResource(R.string.edit_country_hint)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            singleLine = true,
        )
        ExposedDropdownMenu(open && matches.isNotEmpty(), { open = false }) {
            matches.take(if (typed.isBlank() || matches.size == names.size) names.size else 8).forEach { (code, name) ->
                DropdownMenuItem({ Text("${HomeCountry.flag(code)}  $name") }, { onChoose(code); typed = name; open = false })
            }
        }
    }
}

@Composable
private fun SpecSection(group: SpecGroup, viewModel: EditCarViewModel) {
    var open by rememberSaveable { mutableStateOf(false) }
    val fields = SpecField.entries.filter { it.group == group }
    val filled = fields.count { !viewModel.specs[it].isNullOrBlank() }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            Text(stringResource(group.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.specs_filled, filled, fields.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        if (open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
                fields.forEach { field ->
                    val values = field.options?.let { stringArrayResource(it).toList() } ?: CarLists.values(field)
                    ListField(stringResource(field.label), viewModel.specs[field].orEmpty(), values, hint = field.example) { viewModel.specs[field] = it }
                }
            }
        }
    }
}

/** Usual values in the owner's language. */
@get:ArrayRes
private val SpecField.options: Int?
    get() = when (this) {
        SpecField.BODY_STYLE -> R.array.options_body
        SpecField.STEERING_SIDE -> R.array.options_steering
        SpecField.FUEL -> R.array.options_fuel
        SpecField.FUEL_SYSTEM -> R.array.options_fuel_system
        SpecField.IGNITION -> R.array.options_ignition
        SpecField.GEARBOX -> R.array.options_gearbox
        SpecField.DRIVEN_WHEELS -> R.array.options_driven
        SpecField.FRONT_BRAKES, SpecField.REAR_BRAKES -> R.array.options_brakes
        SpecField.SUSPENSION -> R.array.options_suspension
        SpecField.WHEELS -> R.array.options_wheels
        SpecField.VOLTAGE -> R.array.options_voltage
        SpecField.CHARGING -> R.array.options_charging
        SpecField.COOLANT -> R.array.options_coolant
        else -> null
    }

/** Lets the assistant look up the empty fields. */
@Composable
private fun FillPanel(viewModel: EditCarViewModel, onOpenModels: () -> Unit) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val accent = Accent.LAVENDER.colors
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(accent.container).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.fill_title), style = MaterialTheme.typography.titleMedium, color = accent.ink)
        Text(stringResource(R.string.fill_body), color = accent.ink)
        val loading = engine as? EngineState.Loading
        when (val fill = viewModel.fill) {
            EditCarViewModel.Fill.Loading -> loading?.let { LoadingProgress(it) }
            is EditCarViewModel.Fill.Running -> {
                LinearProgressIndicator({ (fill.part - 0.5f) / fill.parts }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.fill_running, stringResource(fill.group.label), fill.part, fill.parts), color = accent.ink)
                TextButton(viewModel::closeFill) { Text(stringResource(R.string.assistant_stop)) }
            }
            else -> {
                if (!viewModel.hasModel) {
                    Text(stringResource(R.string.find_no_model), color = accent.ink)
                    OutlinedButton(onOpenModels) { Text(stringResource(R.string.assistant_open_engine)) }
                    return@Column
                }
                Row(
                    Modifier.fillMaxWidth().toggleable(viewModel.fillFromWeb, role = Role.Switch) { viewModel.fillFromWeb = it },
                    Arrangement.spacedBy(16.dp),
                    Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.fill_web), Modifier.weight(1f), color = accent.ink)
                    Switch(viewModel.fillFromWeb, onCheckedChange = null)
                }
                Button(viewModel::fillSpecs, Modifier.fillMaxWidth(), enabled = viewModel.canFill) { Text(stringResource(R.string.fill_start)) }
                if (!viewModel.canFill) Text(stringResource(R.string.fill_needs_model), style = MaterialTheme.typography.bodySmall, color = accent.ink)
                if (fill is EditCarViewModel.Fill.Failed) Text(stringResource(R.string.find_failed_body, explain(fill.reason)), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    (viewModel.fill as? EditCarViewModel.Fill.Found)?.let { FoundSpecsDialog(it.result, viewModel::accept, viewModel::closeFill) }
}

@Composable
private fun FoundSpecsDialog(result: FoundSpecs, onAccept: (List<FoundSpec>) -> Unit, onDismiss: () -> Unit) {
    // Values from the owner's documents are ticked. A web page can be about another version of the car.
    val chosen = remember { mutableStateListOf(*result.specs.filterNot { it.fromWeb }.toTypedArray()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (result.specs.isEmpty()) R.string.fill_nothing_title else R.string.fill_found_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (result.specs.isEmpty()) R.string.fill_nothing_body else R.string.fill_found_body))
                result.webFailed?.let { Text(stringResource(R.string.found_web_failed, explain(it)), color = MaterialTheme.colorScheme.error) }
                if (result.specs.size > 1) {
                    val all = result.specs.all { it in chosen }
                    TextButton({ if (all) chosen.clear() else chosen += result.specs.filter { it !in chosen } }, Modifier.align(Alignment.End)) {
                        Text(stringResource(if (all) R.string.found_none else R.string.found_all))
                    }
                }
                result.specs.forEach { spec ->
                    val toggle = { if (spec in chosen) chosen.remove(spec) else chosen.add(spec); Unit }
                    Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.Top) {
                        Checkbox(spec in chosen, { toggle() })
                        Column(Modifier.weight(1f).padding(top = 12.dp)) {
                            Text(stringResource(spec.field?.label ?: R.string.edit_engine), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(spec.value, style = MaterialTheme.typography.titleSmall)
                            Text(spec.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (result.specs.isEmpty()) TextButton(onDismiss) { Text(stringResource(R.string.ok)) }
            else TextButton({ onAccept(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text(stringResource(R.string.found_keep)) }
        },
        dismissButton = { if (result.specs.isNotEmpty()) TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A text field with a list of usual values, which narrows down while typing. Any other text can be typed too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListField(
    label: String,
    value: String,
    values: List<String>,
    modifier: Modifier = Modifier,
    hint: Int? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    if (values.isEmpty()) return Field(label, value, modifier, hint, keyboard = keyboard, onChange = onChange)
    var open by remember { mutableStateOf(false) }
    val matches = remember(value, values) { CarLists.matching(value, values) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); open = true },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            label = { Text(label) },
            placeholder = hint?.let { { Text(stringResource(it)) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = KeyboardCapitalization.Sentences),
        )
        ExposedDropdownMenu(open && matches.isNotEmpty(), { open = false }) {
            matches.forEach { DropdownMenuItem({ Text(it) }, { onChange(it); open = false }) }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    hint: Int? = null,
    minLines: Int = 1,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = hint?.let { { Text(stringResource(it)) } },
        singleLine = minLines == 1,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization),
    )
}
