package com.carangels.app.ui.card

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.carangels.app.R
import com.carangels.app.data.Car
import com.carangels.app.data.CarSpec
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.HomeCountry
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.garage.CarPhoto
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CardViewModel(carId: String, private val garage: GarageRepository) : ViewModel() {
    data class State(val car: Car, val specs: Map<SpecField, String>)

    val state = combine(garage.observeCar(carId), garage.observeSpecs(carId)) { car, specs ->
        car?.let { State(it, specs.associate { spec: CarSpec -> spec.field to spec.value }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun photo(car: Car): File? = garage.photoFile(car)
}

// The card is a printed object: it keeps its own paper colours in dark mode and when shared.
private val Paper = Color(0xFFFFFDF7)
private val Ink = Color(0xFF1D211E)
private val Faded = Color(0xFF5A5F57)
private val Green = Color(0xFF1F4D3A)
private val Brass = Color(0xFFD9B45B)
private val CardShape = RoundedCornerShape(16.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardScreen(viewModel: CardViewModel, onBack: () -> Unit, onEdit: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showNumbers by rememberSaveable { mutableStateOf(false) }
    val front = rememberGraphicsLayer()
    val back = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.card_title)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        val (car, specs) = state ?: return@Scaffold
        val rows = cardRows(car, specs, showNumbers)
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 420.dp), Arrangement.spacedBy(16.dp)) {
                CardFront(car, specs, viewModel.photo(car), Modifier.recordTo(front))
                CardBack(car, rows, Modifier.recordTo(back))

                Row(
                    Modifier.fillMaxWidth().clickable { showNumbers = !showNumbers },
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.card_numbers))
                        Text(
                            stringResource(R.string.card_numbers_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(showNumbers, { showNumbers = it })
                }
                val missing = SpecField.entries.count { specs[it].isNullOrBlank() }
                if (missing > 0) {
                    OutlinedButton(onEdit, Modifier.fillMaxWidth()) { Text(stringResource(R.string.card_complete, missing)) }
                }
                val text = cardText(car, rows)
                Button(
                    {
                        scope.launch {
                            val sides = listOf(front, back).map { it.toImageBitmap().asAndroidBitmap() }
                            val picture = withContext(Dispatchers.IO) { saveCard(context, sides) }
                            context.share(picture, text)
                        }
                    },
                    Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.card_share)) }
            }
        }
    }
}

/** Everything known about the car, by group. Empty groups are left out. */
@Composable
private fun cardRows(car: Car, specs: Map<SpecField, String>, showNumbers: Boolean): List<Pair<String, List<Pair<String, String>>>> =
    SpecGroup.entries.map { group ->
        val general = when (group) {
            SpecGroup.IDENTITY -> listOf(
                stringResource(R.string.edit_make) to car.make,
                stringResource(R.string.edit_model) to car.model,
                stringResource(R.string.edit_year) to car.year?.toString().orEmpty(),
                stringResource(R.string.edit_chassis) to if (showNumbers) car.chassisNumber else "",
                stringResource(R.string.edit_mileage) to car.odometerKm?.let { car.unit.formatBoth(it) }.orEmpty(),
                stringResource(R.string.edit_country) to car.country?.let { HomeCountry.name(it) }.orEmpty(),
            )
            SpecGroup.ENGINE -> listOf(stringResource(R.string.edit_engine) to car.engine)
            else -> emptyList()
        }
        val details = SpecField.entries
            .filter { it.group == group && (showNumbers || !it.identifies) }
            .map { stringResource(it.label) to specs[it].orEmpty() }
        stringResource(group.label) to (general + details).filter { it.second.isNotBlank() }
    }.filter { it.second.isNotEmpty() }

@Composable
private fun CardFront(car: Car, specs: Map<SpecField, String>, photo: File?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(Paper).padding(12.dp)) {
        Column(Modifier.border(3.dp, Green).padding(3.dp).border(1.dp, Brass)) {
            Box {
                CarPhoto(photo, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
                car.year?.let {
                    Text(
                        it.toString(),
                        color = Ink,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.align(Alignment.TopStart).background(Brass).padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Column(Modifier.fillMaxWidth().background(Green).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(car.name, color = Paper, style = MaterialTheme.typography.headlineMedium)
                Text("${car.make} ${car.model}".trim(), color = Brass, style = MaterialTheme.typography.titleMedium)
            }
        }
        val highlights = listOf(
            R.string.edit_engine to car.engine.ifBlank { specs[SpecField.DISPLACEMENT].orEmpty() },
            SpecField.POWER.label to specs[SpecField.POWER].orEmpty(),
            SpecField.GEARBOX.label to specs[SpecField.GEARBOX].orEmpty(),
            SpecField.BODY_STYLE.label to specs[SpecField.BODY_STYLE].orEmpty(),
        ).filter { it.second.isNotBlank() }.take(3)
        if (highlights.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                highlights.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(label), color = Faded, style = MaterialTheme.typography.labelMedium)
                        Text(value, color = Ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        car.photoCredit?.let {
            Text(
                stringResource(R.string.photo_credit, it),
                color = Faded,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun CardBack(car: Car, groups: List<Pair<String, List<Pair<String, String>>>>, modifier: Modifier) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(Paper).padding(12.dp)) {
        Column(Modifier.border(3.dp, Green).padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Text(car.name, color = Green, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.card_subtitle), color = Faded, style = MaterialTheme.typography.bodySmall)
            groups.forEach { (title, rows) ->
                Text(
                    title,
                    color = Ink,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp),
                )
                HorizontalDivider(color = Brass)
                rows.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        Text(label, Modifier.weight(0.42f), color = Faded, style = MaterialTheme.typography.bodyMedium)
                        Text(value, Modifier.weight(0.58f), color = Ink, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

private fun Modifier.recordTo(layer: GraphicsLayer) = drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** The same details as text, ready to paste into a message to a parts supplier. */
private fun cardText(car: Car, groups: List<Pair<String, List<Pair<String, String>>>>): String =
    (listOf(car.identity) + groups.flatMap { it.second }.map { (label, value) -> "$label: $value" }).joinToString("\n")

private fun saveCard(context: Context, sides: List<Bitmap>): File {
    val gap = 40
    val width = sides.maxOf { it.width } + 2 * gap
    val picture = Bitmap.createBitmap(width, sides.sumOf { it.height + gap } + gap, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(picture)
    canvas.drawColor(AndroidColor.rgb(0xE6, 0xDF, 0xCC))
    var y = gap.toFloat()
    for (side in sides) {
        canvas.drawBitmap(side.copy(Bitmap.Config.ARGB_8888, false), gap.toFloat(), y, null)
        y += side.height + gap
    }
    val folder = File(context.cacheDir, "shared").apply { mkdirs() }
    return File(folder, "car-card.png").also { file ->
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

private fun Context.share(picture: File, text: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", picture)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri) // Lets the share sheet show a preview.
    startActivity(Intent.createChooser(send, null))
}
