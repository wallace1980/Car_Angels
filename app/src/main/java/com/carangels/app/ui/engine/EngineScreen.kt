package com.carangels.app.ui.engine

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.Accelerator
import com.carangels.app.ai.DeviceProfile
import com.carangels.app.ai.EngineState
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.ConfirmDelete
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineScreen(viewModel: EngineViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    // Android has no file type for .litertlm, so every file is offered and the name is checked on import.
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(viewModel::import) }
    var deleting by remember { mutableStateOf<File?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.engine_title)) }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading(R.string.engine_models)
            if (models.isEmpty()) Text(stringResource(R.string.engine_models_empty))
            models.forEach { model ->
                ModelRow(
                    model = model,
                    state = state,
                    onLoad = { viewModel.load(model) },
                    onUnload = viewModel::unload,
                    onDelete = { deleting = model },
                )
            }
            val progress = viewModel.importProgress
            if (progress != null) {
                LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.engine_importing, progress))
            } else {
                OutlinedButton({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.engine_import))
                }
            }
            viewModel.importError?.let {
                Text(stringResource(R.string.engine_import_failed, it), color = MaterialTheme.colorScheme.error)
            }

            Heading(R.string.engine_run_on)
            val choices = listOf(null) + Accelerator.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                choices.forEachIndexed { index, accelerator ->
                    SegmentedButton(
                        selected = viewModel.choice == accelerator,
                        onClick = { viewModel.choose(accelerator) },
                        shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                        label = { Text(accelerator?.name ?: stringResource(R.string.engine_auto)) },
                    )
                }
            }
            viewModel.skipped.forEach {
                Text(stringResource(R.string.engine_skipped, it.name), style = MaterialTheme.typography.bodyMedium)
            }

            Heading(R.string.engine_phone)
            PhoneFacts(viewModel.device)
        }
    }

    deleting?.let { model ->
        ConfirmDelete(
            title = stringResource(R.string.engine_delete_title, model.name),
            body = stringResource(R.string.engine_delete_body),
            onConfirm = { viewModel.delete(model) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun Heading(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ModelRow(model: File, state: EngineState, onLoad: () -> Unit, onUnload: () -> Unit, onDelete: () -> Unit) {
    val status = when (state) {
        is EngineState.Ready -> if (state.model == model.name) stringResource(R.string.engine_ready, state.accelerator.name) else null
        is EngineState.Loading -> if (state.model == model.name) stringResource(R.string.engine_loading, state.accelerator.name) else null
        is EngineState.Failed -> if (state.model == model.name) stringResource(R.string.engine_failed, state.reason) else null
        EngineState.Idle -> null
    }
    val loaded = state is EngineState.Ready && state.model == model.name
    val loading = state is EngineState.Loading
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(model.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                status ?: Formatter.formatShortFileSize(LocalContext.current, model.length()),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state is EngineState.Failed && status != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (loaded) {
            OutlinedButton(onUnload) { Text(stringResource(R.string.engine_unload)) }
        } else {
            Button(onLoad, enabled = !loading) { Text(stringResource(R.string.engine_load)) }
        }
        IconButton(onDelete, enabled = !loading) {
            Icon(Icons.Default.Delete, stringResource(R.string.engine_delete_title, model.name))
        }
    }
}

@Composable
private fun PhoneFacts(device: DeviceProfile) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    Fact(R.string.engine_chip, device.chip)
    Fact(R.string.engine_memory, stringResource(R.string.engine_memory_value, size(device.freeMemory), size(device.totalMemory)))
    Fact(R.string.engine_cpu, stringResource(R.string.engine_cpu_value, device.cpuCores, device.cpuThreads))
    Fact(R.string.engine_gpu, stringResource(if (device.hasGpu) R.string.engine_available else R.string.engine_gpu_unavailable))
    Fact(
        R.string.engine_npu,
        if (device.hasNpu) stringResource(R.string.engine_npu_available, device.chip)
        else stringResource(R.string.engine_npu_unavailable),
    )
    Fact(R.string.engine_storage, size(device.freeStorage))
}

@Composable
private fun Fact(label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(label), Modifier.weight(0.35f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.65f))
    }
}
