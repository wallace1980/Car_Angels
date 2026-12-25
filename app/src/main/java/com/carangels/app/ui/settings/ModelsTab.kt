package com.carangels.app.ui.settings

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.CatalogModel
import com.carangels.app.ai.DownloadState
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.ai.ModelOrder
import com.carangels.app.explain
import com.carangels.app.ui.ConfirmDelete
import java.io.File

@Composable
fun ModelsTab(viewModel: SettingsViewModel) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    // Android has no file type for .litertlm, so every file is offered and the name is checked on import.
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(viewModel::import) }
    var order by rememberSaveable { mutableStateOf(ModelOrder.QUALITY) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var starting by remember { mutableStateOf<CatalogModel?>(null) }

    SettingsPage {
        Heading(R.string.models_installed)
        if (installed.isEmpty()) Text(stringResource(R.string.models_none))
        installed.forEach { model ->
            InstalledModel(
                model = model,
                engine = engine,
                onLoad = { viewModel.load(model) },
                onUnload = viewModel::unload,
                onDelete = { deleting = model },
            )
        }

        Heading(R.string.models_free)
        Text(
            stringResource(R.string.models_free_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            ModelOrder.entries.forEach {
                FilterChip(order == it, { order = it }, label = { Text(stringResource(it.label)) })
            }
        }
        val names = installed.map { it.name }
        ModelCatalog.models.filterNot { it.fileName in names }.sortedWith(order.comparator).forEach { model ->
            FreeModel(
                model = model,
                download = downloads[model.fileName],
                // Phones report a little less than the size on the box.
                fits = viewModel.device.totalMemory > model.phoneMemory * 0.85 * 1_000_000_000,
                onDownload = { starting = model },
                onCancel = { viewModel.cancelDownload(model) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        Heading(R.string.models_own)
        val progress = viewModel.importProgress
        if (progress != null) {
            LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.models_importing, progress))
        } else {
            OutlinedButton({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.models_import))
            }
        }
        viewModel.importError?.let {
            Text(stringResource(R.string.models_import_failed, explain(it)), color = MaterialTheme.colorScheme.error)
        }
    }

    starting?.let { model ->
        ConfirmDownload(model, viewModel.device.freeStorage, { viewModel.download(model, it) }, { starting = null })
    }
    deleting?.let { model ->
        ConfirmDelete(
            title = stringResource(R.string.models_delete_title, model.title),
            body = stringResource(R.string.models_delete_body, size(model.length())),
            onConfirm = { viewModel.delete(model) },
            onDismiss = { deleting = null },
        )
    }
}

private val File.title get() = ModelCatalog.byFile(name)?.name ?: name

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun InstalledModel(
    model: File,
    engine: EngineState,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit,
) {
    val size = size(model.length())
    val status = when (engine) {
        is EngineState.Ready -> if (engine.model == model.name) stringResource(R.string.engine_ready, engine.accelerator.name) else null
        is EngineState.Loading -> if (engine.model == model.name) stringResource(R.string.engine_loading, engine.accelerator.name) else null
        is EngineState.Failed -> if (engine.model == model.name) stringResource(R.string.engine_failed, explain(engine.reason)) else null
        EngineState.Idle -> null
    }
    val loaded = engine is EngineState.Ready && engine.model == model.name
    val loading = engine is EngineState.Loading
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(model.title, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.models_uses_storage, size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            status?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (engine is EngineState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (loaded) {
            OutlinedButton(onUnload) { Text(stringResource(R.string.engine_unload)) }
        } else {
            Button(onLoad, enabled = !loading) { Text(stringResource(R.string.engine_load)) }
        }
        IconButton(onDelete, enabled = !loading) {
            Icon(Icons.Default.Delete, stringResource(R.string.models_delete, model.title))
        }
    }
}

@Composable
private fun FreeModel(
    model: CatalogModel,
    download: DownloadState?,
    fits: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Text(model.name, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(model.summary), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.models_facts, size(model.bytes), size(model.memory)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.models_maker, model.maker, model.license),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (download) {
            is DownloadState.Running -> {
                LinearProgressIndicator({ download.percent / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(stringResource(if (download.waiting) R.string.models_waiting else R.string.models_downloading, download.percent))
                    TextButton(onCancel) { Text(stringResource(R.string.cancel)) }
                }
            }
            DownloadState.Checking -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                Text(stringResource(R.string.models_checking))
            }
            is DownloadState.Failed, null -> {
                if (download is DownloadState.Failed) {
                    Text(stringResource(R.string.models_download_failed, explain(download.reason)), color = MaterialTheme.colorScheme.error)
                }
                if (fits) {
                    Button(onDownload) { Text(stringResource(R.string.models_download, size(model.bytes))) }
                } else {
                    Text(stringResource(R.string.models_needs_memory, model.phoneMemory), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ConfirmDownload(model: CatalogModel, free: Long, onConfirm: (wifiOnly: Boolean) -> Unit, onDismiss: () -> Unit) {
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.models_confirm_title, model.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.models_confirm_body, size(model.bytes), size(free)))
                Row(
                    Modifier.fillMaxWidth().clickable { wifiOnly = !wifiOnly },
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.models_wifi_only))
                    Switch(wifiOnly, { wifiOnly = it })
                }
            }
        },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm(wifiOnly) }) { Text(stringResource(R.string.models_confirm)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
