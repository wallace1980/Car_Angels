package com.carangels.app.ui.garage

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.R
import com.carangels.app.data.Car
import com.carangels.app.data.GarageRepository
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.ConfirmDelete
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID

class EditCarViewModel(carId: String?, private val garage: GarageRepository) : ViewModel() {
    val isNew = carId == null
    var car by mutableStateOf(Car(id = carId ?: UUID.randomUUID().toString(), name = "", createdAt = System.currentTimeMillis()))
    var newPhoto by mutableStateOf<Uri?>(null)
    var finished by mutableStateOf(false)
        private set
    var deleted by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var busy by mutableStateOf(!isNew)

    val canSave get() = car.name.isNotBlank() && !busy
    val savedPhoto: File? get() = garage.photoFile(car)

    init {
        if (carId != null) {
            viewModelScope.launch {
                garage.car(carId)?.let { car = it }
                busy = false
            }
        }
    }

    fun save() {
        busy = true
        viewModelScope.launch {
            try {
                garage.saveCar(car.trimmed(), newPhoto)
                finished = true
            } catch (e: IOException) {
                error = e.message ?: e.toString()
                busy = false
            }
        }
    }

    fun delete() {
        busy = true
        viewModelScope.launch {
            garage.deleteCar(car.id)
            deleted = true
        }
    }

    private fun Car.trimmed() = copy(
        name = name.trim(),
        make = make.trim(),
        model = model.trim(),
        engine = engine.trim(),
        mileage = mileage.trim(),
        chassisNumber = chassisNumber.trim(),
        description = description.trim(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCarScreen(viewModel: EditCarViewModel, onDone: () -> Unit, onDeleted: () -> Unit) {
    LaunchedEffect(viewModel.finished) { if (viewModel.finished) onDone() }
    LaunchedEffect(viewModel.deleted) { if (viewModel.deleted) onDeleted() }

    val pickPhoto = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> uri?.let { viewModel.newPhoto = it } }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val photo: Any? = viewModel.newPhoto ?: viewModel.savedPhoto
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CarPhoto(photo, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Text(
                    stringResource(if (photo == null) R.string.edit_photo_add else R.string.edit_photo_change),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp),
                )
            }
            viewModel.error?.let {
                Text(stringResource(R.string.edit_failed, it), color = MaterialTheme.colorScheme.error)
            }

            Field(R.string.edit_name, car.name, hint = R.string.edit_name_hint) { viewModel.car = car.copy(name = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(R.string.edit_make, car.make, Modifier.weight(1f)) { viewModel.car = car.copy(make = it) }
                Field(R.string.edit_model, car.model, Modifier.weight(1f)) { viewModel.car = car.copy(model = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(R.string.edit_year, car.year?.toString().orEmpty(), Modifier.weight(1f), keyboard = KeyboardType.Number) {
                    viewModel.car = car.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull())
                }
                Field(R.string.edit_mileage, car.mileage, Modifier.weight(1f)) { viewModel.car = car.copy(mileage = it) }
            }
            Field(R.string.edit_engine, car.engine) { viewModel.car = car.copy(engine = it) }
            Field(R.string.edit_chassis, car.chassisNumber, capitalization = KeyboardCapitalization.Characters) {
                viewModel.car = car.copy(chassisNumber = it)
            }
            Field(R.string.edit_description, car.description, hint = R.string.edit_description_hint, minLines = 3) {
                viewModel.car = car.copy(description = it)
            }
            if (!viewModel.isNew) {
                TextButton(onClick = { confirmDelete = true }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.edit_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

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
private fun Field(
    label: Int,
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
        label = { Text(stringResource(label)) },
        placeholder = hint?.let { { Text(stringResource(it)) } },
        singleLine = minLines == 1,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization),
    )
}
