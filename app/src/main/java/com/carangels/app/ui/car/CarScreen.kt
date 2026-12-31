package com.carangels.app.ui.car

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import com.carangels.app.ui.PillTab
import com.carangels.app.ui.PillTabs
import com.carangels.app.ui.TabContent
import com.carangels.app.ui.garage.CarPhoto
import com.carangels.app.ui.theme.Accent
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ui.BackButton

private const val ASSISTANT = 1
private const val SERVICE = 2
private const val OUT_SERVICES = 3

private val TABS = listOf(
    PillTab(R.string.car_tab_documents, R.drawable.ic_description, Accent.SKY),
    PillTab(R.string.car_tab_assistant, R.drawable.ic_forum, Accent.LAVENDER),
    PillTab(R.string.car_tab_service, R.drawable.ic_handyman, Accent.SAGE),
    PillTab(R.string.car_tab_out_services, R.drawable.ic_receipt_long, Accent.BUTTER),
    PillTab(R.string.car_tab_state, R.drawable.ic_vital_signs, Accent.ROSE),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarScreen(
    viewModel: CarViewModel,
    serviceViewModel: ServiceViewModel,
    outServiceViewModel: OutServiceViewModel,
    stateViewModel: StateViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenCard: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenStore: () -> Unit,
) {
    val car by viewModel.car.collectAsStateWithLifecycle()
    val place by viewModel.place.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var notes by rememberSaveable { mutableStateOf(false) }
    // The colour of the car's stamp continues in the bar above its screens.
    val bar by animateColorAsState(place?.let { Accent.ofCar(it).colors.container } ?: MaterialTheme.colorScheme.surface, tween(300), label = "bar")
    val ink = place?.let { Accent.ofCar(it).colors.ink } ?: MaterialTheme.colorScheme.onSurface
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        car?.let { CarPhoto(viewModel.photo(it), Modifier.size(44.dp).clip(CircleShape)) }
                        Column {
                            Text(car?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            car?.identity?.takeIf { it.isNotEmpty() }?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onOpenCard) { Icon(painterResource(R.drawable.ic_id_card), stringResource(R.string.card_open)) }
                    IconButton(onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.car_edit)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bar, titleContentColor = ink, navigationIconContentColor = ink, actionIconContentColor = ink,
                ),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            PillTabs(TABS, tab) { tab = it }
            TabContent(tab, Modifier.weight(1f)) { shown ->
                when (shown) {
                    0 -> DocumentsTab(viewModel, notes, onNotes = { notes = it }, onOpenStore, onOpenModels, onOpenAssistant = { tab = ASSISTANT })
                    ASSISTANT -> AssistantTab(viewModel, car?.name.orEmpty(), onOpenModels, onOpenStore, onOpenNotes = { notes = true; tab = 0 })
                    SERVICE -> ServiceTab(serviceViewModel, onEditCar = onEdit, onOpenModels = onOpenModels)
                    OUT_SERVICES -> OutServicesTab(outServiceViewModel)
                    else -> StateTab(stateViewModel, onOpenModels)
                }
            }
        }
    }
}
