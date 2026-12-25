package com.carangels.app.ui.car

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ui.BackButton

private const val NOTES = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarScreen(
    viewModel: CarViewModel,
    serviceViewModel: ServiceViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenCard: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenStore: () -> Unit,
) {
    val car by viewModel.car.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(car?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        car?.identity?.takeIf { it.isNotEmpty() }?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    TextButton(onOpenCard) { Text(stringResource(R.string.card_open)) }
                    IconButton(onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.car_edit)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            // Four tabs with long names in some languages: they scroll instead of being cut.
            PrimaryScrollableTabRow(tab, edgePadding = 0.dp) {
                Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.car_tab_documents)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.car_tab_assistant)) })
                Tab(tab == 2, { tab = 2 }, text = { Text(stringResource(R.string.car_tab_service)) })
                Tab(tab == NOTES, { tab = NOTES }, text = { Text(stringResource(R.string.car_tab_notes)) })
            }
            when (tab) {
                0 -> DocumentsTab(viewModel, onOpenStore)
                1 -> AssistantTab(viewModel, car?.name.orEmpty(), onOpenModels, onOpenStore, onOpenNotes = { tab = NOTES })
                NOTES -> NotesTab(viewModel, onOpenAssistant = { tab = 1 })
                else -> ServiceTab(serviceViewModel, onEditCar = onEdit, onOpenModels = onOpenModels)
            }
        }
    }
}
