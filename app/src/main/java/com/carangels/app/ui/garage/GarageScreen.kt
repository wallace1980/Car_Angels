package com.carangels.app.ui.garage

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.carangels.app.ThemeSetting
import com.carangels.app.ai.ModelUpdates
import com.carangels.app.data.Store
import com.carangels.app.data.UNLIMITED
import com.carangels.app.ui.RoadScene
import com.carangels.app.ui.ThemeToggle
import com.carangels.app.ui.UpdateReminder
import com.carangels.app.ui.pressable
import com.carangels.app.ui.theme.Accent
import java.text.NumberFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.carangels.app.R
import com.carangels.app.data.Car
import com.carangels.app.data.CarWithCount
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.HomeCountry
import com.carangels.app.ui.EmptyState
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class GarageViewModel(private val garage: GarageRepository, store: Store, val theme: ThemeSetting, private val updates: ModelUpdates) : ViewModel() {
    /** Null until the database has answered, so the empty state does not flash at launch. */
    val cars = garage.observeCars().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val plan = store.cars.active

    /** A new version of the model in use, or null. */
    val modelReminder = updates.reminder

    fun remindLater() {
        modelReminder.value?.let(updates::later)
    }

    fun photo(car: Car): File? = garage.photoFile(car)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    viewModel: GarageViewModel,
    onOpenCar: (String) -> Unit,
    onAddCar: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStore: () -> Unit,
) {
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val limit = viewModel.plan.collectAsStateWithLifecycle().value.limit
    val reminder by viewModel.modelReminder.collectAsStateWithLifecycle()
    var full by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.garage_title), style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    ThemeToggle(viewModel.theme)
                    IconButton(onOpenSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings_title)) }
                },
            )
        },
        floatingActionButton = {
            if (!cars.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.garage_add)) },
                    // Material hides the text from screen readers here, so the icon carries the label.
                    icon = { Icon(Icons.Default.Add, stringResource(R.string.garage_add)) },
                    onClick = { if (cars.orEmpty().size >= limit) full = true else onAddCar() },
                )
            }
        },
    ) { padding ->
        val list = cars ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.garage_empty_title),
                body = stringResource(R.string.garage_empty_body),
                action = stringResource(R.string.garage_add),
                onAction = onAddCar,
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { Welcome(list, limit) }
                reminder?.let {
                    item(key = "reminder", span = { GridItemSpan(maxLineSpan) }) {
                        UpdateReminder(it, onOpenSettings, viewModel::remindLater, Modifier.animateItem())
                    }
                }
                itemsIndexed(list, key = { _, entry -> entry.car.id }) { index, entry ->
                    CarStamp(entry, Accent.ofCar(index), viewModel.photo(entry.car), Modifier.animateItem(), onClick = { onOpenCar(entry.car.id) })
                }
            }
        }
    }
    if (full) GarageFull(limit, onOpenStore, onDismiss = { full = false })
}

/** Shown instead of the form for a new car when the paid level has no room for it. */
@Composable
fun GarageFull(limit: Int, onOpenStore: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_garage_home), contentDescription = null) },
        title = { Text(stringResource(R.string.garage_full_title)) },
        text = { Text(pluralStringResource(R.plurals.garage_full_body, limit, limit)) },
        confirmButton = { TextButton({ onDismiss(); onOpenStore() }) { Text(stringResource(R.string.documents_limit_action)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The picture above the stamps, with what is in the garage. */
@Composable
private fun Welcome(cars: List<CarWithCount>, limit: Int) {
    Box(Modifier.fillMaxWidth().height(168.dp).clip(MaterialTheme.shapes.large)) {
        RoadScene(Modifier.fillMaxSize())
        Row(Modifier.align(Alignment.TopStart).padding(14.dp), Arrangement.spacedBy(8.dp)) {
            val number = NumberFormat.getIntegerInstance()
            Count(R.drawable.ic_directions_car, if (limit == UNLIMITED) number.format(cars.size) else stringResource(R.string.garage_places, cars.size, limit), pluralStringResource(R.plurals.garage_cars, cars.size, cars.size))
            val documents = cars.sumOf { it.documentCount }
            Count(R.drawable.ic_description, number.format(documents), pluralStringResource(R.plurals.garage_documents, documents, documents))
        }
    }
}

@Composable
private fun Count(@DrawableRes icon: Int, text: String, description: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = description },
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun CarStamp(entry: CarWithCount, accent: Accent, photo: File?, modifier: Modifier, onClick: () -> Unit) {
    val car = entry.car
    val shape = remember { StampShape() }
    val colors = accent.colors
    Column(
        modifier
            .fillMaxWidth()
            .pressable(shape, onClick)
            .background(colors.container)
            .padding(12.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.05f).clip(MaterialTheme.shapes.extraSmall)) {
            CarPhoto(photo, Modifier.fillMaxSize())
            car.country?.let { country ->
                val name = HomeCountry.name(country)
                Text(
                    HomeCountry.flag(country),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clearAndSetSemantics { contentDescription = name },
                )
            }
            // The year sits where a stamp shows its face value.
            car.year?.let {
                Text(
                    it.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(colors.container)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            car.name,
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        // Fixed line counts keep every stamp the same size, as in an album.
        Text(
            listOf(car.make, car.model).filter { it.isNotBlank() }.joinToString(" "),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            car.description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_description), contentDescription = null, Modifier.size(16.dp), tint = colors.ink)
            Text(pluralStringResource(R.plurals.garage_documents, entry.documentCount, entry.documentCount), style = MaterialTheme.typography.labelLarge, color = colors.ink)
        }
    }
}

/** The car's photo, or a drawn car when there is none. [photo] is a File, a Uri or JPEG bytes. */
@Composable
fun CarPhoto(photo: Any?, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
        if (photo == null) {
            Icon(
                painterResource(R.drawable.ic_car),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(0.55f),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            AsyncImage(photo, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
