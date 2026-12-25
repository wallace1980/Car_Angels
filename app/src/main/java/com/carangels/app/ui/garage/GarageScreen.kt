package com.carangels.app.ui.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.items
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

class GarageViewModel(private val garage: GarageRepository) : ViewModel() {
    /** Null until the database has answered, so the empty state does not flash at launch. */
    val cars = garage.observeCars().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun photo(car: Car): File? = garage.photoFile(car)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarageScreen(
    viewModel: GarageViewModel,
    onOpenCar: (String) -> Unit,
    onAddCar: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.garage_title), style = MaterialTheme.typography.headlineMedium) },
                actions = {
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
                    onClick = onAddCar,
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
                items(list, key = { it.car.id }) { entry ->
                    CarStamp(entry, viewModel.photo(entry.car), onClick = { onOpenCar(entry.car.id) })
                }
            }
        }
    }
}

@Composable
private fun CarStamp(entry: CarWithCount, photo: File?, onClick: () -> Unit) {
    val car = entry.car
    val shape = remember { StampShape() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.15f)) {
            CarPhoto(photo, Modifier.fillMaxSize())
            car.country?.let { country ->
                val name = HomeCountry.name(country)
                Text(
                    HomeCountry.flag(country),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clearAndSetSemantics { contentDescription = name },
                )
            }
            // The year sits where a stamp shows its face value.
            car.year?.let {
                Text(
                    it.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            car.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        // Fixed line counts keep every stamp the same size, as in an album.
        Text(
            listOf(car.make, car.model).filter { it.isNotBlank() }.joinToString(" "),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            car.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            pluralStringResource(R.plurals.garage_documents, entry.documentCount, entry.documentCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(top = 6.dp),
        )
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
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        } else {
            AsyncImage(photo, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
