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
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.HomeCountry
import com.carangels.app.data.NewPhoto
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.explain
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.ConfirmDelete

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCarScreen(viewModel: EditCarViewModel, onDone: () -> Unit, onDeleted: () -> Unit, onOpenStore: () -> Unit) {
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
                    Field(stringResource(R.string.edit_make), car.make, Modifier.weight(1f)) { viewModel.edit(car.copy(make = it)) }
                    Field(stringResource(R.string.edit_model), car.model, Modifier.weight(1f)) { viewModel.edit(car.copy(model = it)) }
                }
                Field(
                    stringResource(R.string.edit_year),
                    car.year?.toString().orEmpty(),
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
                    Field(stringResource(field.label), viewModel.specs[field].orEmpty(), hint = field.example) { viewModel.specs[field] = it }
                }
            }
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
