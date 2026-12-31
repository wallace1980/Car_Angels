package com.carangels.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.app.NotificationManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.carangels.app.ai.ModelCheckService
import com.carangels.app.ai.ModelStatus
import com.carangels.app.ai.ModelUpdate
import com.carangels.app.ai.ModelUpdates
import com.carangels.app.ai.ModelVersion
import androidx.compose.ui.res.pluralStringResource
import androidx.core.content.edit
import java.text.DateFormat
import java.util.Date
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.CatalogModel
import com.carangels.app.ai.DownloadState
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.explain
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.LoadingProgress
import com.carangels.app.ui.MenuAction
import com.carangels.app.ui.MoreMenu
import java.io.File

@Composable
fun ModelsTab(viewModel: SettingsViewModel, onOpenStore: () -> Unit) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    // Android has no file type for .litertlm, so every file is offered and the name is checked on import.
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(viewModel::import) }
    // A phone too small for every model gets no suggestion, so it sees the whole list with what each one needs.
    var more by rememberSaveable { mutableStateOf(ModelCatalog.best(viewModel.device.totalMemory) == null) }
    var deleting by remember { mutableStateOf<File?>(null) }
    var starting by remember { mutableStateOf<CatalogModel?>(null) }
    val status by viewModel.updates.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        ModelCheckService.dismiss(context)
        viewModel.checkIfOld()
    }
    val notifications = rememberNotifications()

    SettingsPage {
        Heading(R.string.models_installed)
        if (installed.isEmpty()) Text(stringResource(R.string.models_none))
        installed.forEach { model ->
            key(model.name) {
                InstalledModel(
                    model = model,
                    storage = viewModel.storage(model),
                    engine = engine,
                    status = status[model.name],
                    download = downloads[model.name],
                    onUpdate = { version -> ModelCatalog.byFile(model.name)?.let { viewModel.offer(listOf(ModelUpdate(it, version))) } },
                    onCancelUpdate = { ModelCatalog.byFile(model.name)?.let(viewModel::cancelDownload) },
                    onTryAgain = viewModel.updates::tryRejectedAgain,
                    onLoad = { viewModel.load(model) },
                    onUnload = viewModel::unload,
                    onDelete = { deleting = model },
                )
            }
        }

        val updatable = installed.any { ModelCatalog.byFile(it.name) != null }
        if (updatable) Updates(viewModel, status)
        if (installed.isNotEmpty()) TrainingCard(viewModel, onOpenStore)

        val names = installed.map { it.name }
        val best = ModelCatalog.best(viewModel.device.totalMemory)?.takeIf { it.fileName !in names }
        // A download that was started from the longer list stays in view when that is folded again.
        val (first, others) = ModelCatalog.models.filterNot { it.fileName in names }.sortedByDescending { it.quality }.partition { it == best || downloads[it.fileName] != null }
        val offer = @Composable { model: CatalogModel ->
            key(model.fileName) {
                FreeModel(
                    model = model,
                    bytes = viewModel.updates.version(model).bytes,
                    download = downloads[model.fileName],
                    fits = model.fits(viewModel.device.totalMemory),
                    onDownload = { starting = model },
                    onCancel = { viewModel.cancelDownload(model) },
                )
            }
        }
        if (best != null) Heading(R.string.models_recommended)
        first.forEach { offer(it) }

        OutlinedButton({ more = !more }, Modifier.fillMaxWidth()) { Text(stringResource(if (more) R.string.models_less else R.string.models_more)) }
        val progress = viewModel.importProgress
        if (more) {
            if (updatable) Reminder(viewModel.updates, notifications)
            if (others.isNotEmpty()) {
                Heading(R.string.models_free)
                Text(stringResource(R.string.models_free_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            others.forEach {
                offer(it)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Heading(R.string.models_own)
            OutlinedButton({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = progress == null) { Text(stringResource(R.string.models_import)) }
        }
        if (progress != null) {
            LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.models_importing, progress))
        }
        viewModel.importError?.let {
            Text(stringResource(R.string.models_import_failed, explain(it)), color = MaterialTheme.colorScheme.error)
        }
    }

    starting?.let { model ->
        ConfirmDownload(
            title = stringResource(R.string.models_confirm_title, model.name),
            body = stringResource(R.string.models_confirm_body, size(viewModel.updates.version(model).bytes), size(viewModel.device.freeStorage)),
            action = stringResource(R.string.models_confirm),
            onConfirm = { viewModel.download(model, it); notifications.askOnce() },
            onDismiss = { starting = null },
        )
    }
    val offered = viewModel.offered
    if (offered.isNotEmpty()) {
        val names = offered.joinToString("\n") { "• ${it.model.name}" }
        ConfirmDownload(
            title = pluralStringResource(R.plurals.updates_confirm_title, offered.size, offered.size),
            body = "$names\n\n" + stringResource(R.string.updates_confirm_body, size(offered.sumOf { it.version.bytes }), size(viewModel.device.freeStorage)),
            action = stringResource(R.string.updates_confirm),
            onConfirm = { viewModel.update(offered, it); notifications.askOnce() },
            onDismiss = { viewModel.offer(emptyList()) },
        )
    }
    deleting?.let { model ->
        ConfirmDelete(
            title = stringResource(R.string.models_delete_title, model.title),
            body = stringResource(R.string.models_delete_body, size(viewModel.storage(model))),
            onConfirm = { viewModel.delete(model) },
            onDismiss = { deleting = null },
        )
    }
}

/** The button that brings every model up to date, and what the last check found. */
@Composable
private fun Updates(viewModel: SettingsViewModel, status: Map<String, ModelStatus>) {
    val check by viewModel.updates.check.collectAsStateWithLifecycle()
    val checkedAt by viewModel.updates.checkedAt.collectAsStateWithLifecycle()
    val running = check == ModelUpdates.Check.Running
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        FilledTonalButton(viewModel::findUpdates, Modifier.fillMaxWidth(), enabled = !running) {
            Icon(painterResource(R.drawable.ic_system_update_alt), contentDescription = null, Modifier.size(20.dp))
            Text(stringResource(R.string.updates_all), Modifier.padding(start = 8.dp))
        }
        if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
        val failed = check as? ModelUpdates.Check.Failed
        Text(
            when {
                running -> stringResource(R.string.updates_checking)
                failed != null -> stringResource(R.string.updates_failed, explain(failed.reason))
                checkedAt == null -> stringResource(R.string.updates_never)
                else -> {
                    val time = stringResource(R.string.updates_checked, DateUtils.getRelativeTimeSpanString(checkedAt ?: 0).toString())
                    if (status.isNotEmpty() && status.values.all { it.update == null && !it.rejected }) stringResource(R.string.updates_none) + " " + time else time
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (failed != null && !running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Reminder(updates: ModelUpdates, notifications: Notifications) {
    val remind by updates.remind.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().toggleable(remind, role = Role.Switch) { updates.setRemind(it); if (it) notifications.askOnce() },
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.updates_remind), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.updates_remind_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(remind, onCheckedChange = null)
    }
    if (remind && !notifications.allowed) {
        Column {
            Text(stringResource(R.string.updates_blocked), style = MaterialTheme.typography.bodyMedium)
            TextButton(notifications::ask) { Text(stringResource(R.string.updates_allow)) }
        }
    }
}

/** Whether Android lets the app send notifications, and the ways to change that. */
private class Notifications(val allowed: Boolean, private val context: Context, private val request: () -> Unit) {
    private val prefs = context.getSharedPreferences("notifications", Context.MODE_PRIVATE)
    private val asked get() = prefs.getBoolean("asked", false)

    /** Before Android 13 only the phone's settings can change it. */
    private val canRequest get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked

    fun askOnce() {
        if (!allowed && canRequest) ask()
    }

    fun ask() {
        if (canRequest) {
            prefs.edit { putBoolean("asked", true) }
            request()
        } else {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }
}

@Composable
private fun rememberNotifications(): Notifications {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(NotificationManager::class.java) }
    var allowed by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) { allowed = manager.areNotificationsEnabled() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = manager.areNotificationsEnabled() }
    return remember(allowed) { Notifications(allowed, context) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
}

private val File.title get() = ModelCatalog.byFile(name)?.name ?: name

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun InstalledModel(
    model: File,
    storage: Long,
    engine: EngineState,
    status: ModelStatus?,
    download: DownloadState?,
    onUpdate: (ModelVersion) -> Unit,
    onCancelUpdate: () -> Unit,
    onTryAgain: () -> Unit,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onDelete: () -> Unit,
) {
    val size = size(storage)
    val state = when (engine) {
        is EngineState.Ready -> if (engine.model == model.name) stringResource(R.string.engine_ready, engine.accelerator.name) else null
        is EngineState.Loading -> null // The bar below says it.
        is EngineState.Failed -> if (engine.model == model.name) stringResource(R.string.engine_failed, explain(engine.reason)) else null
        EngineState.Idle -> null
    }
    val loaded = engine is EngineState.Ready && engine.model == model.name
    val loading = engine is EngineState.Loading
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                state?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (engine is EngineState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (loaded) {
                Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(stringResource(R.string.models_in_use), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(onLoad, enabled = !loading) { Text(stringResource(R.string.engine_load)) }
            }
            MoreMenu(
                model.title,
                listOfNotNull(
                    MenuAction(stringResource(R.string.engine_unload), onUnload).takeIf { loaded },
                    MenuAction(stringResource(R.string.delete), onDelete),
                ),
                enabled = !loading,
            )
        }
        if (engine is EngineState.Loading && engine.model == model.name) LoadingProgress(engine)
        if (download != null) DownloadProgress(download, onCancelUpdate)
        val busy = download is DownloadState.Running || download == DownloadState.Checking
        if (!busy && status != null) UpdateOffer(model.title, status, onUpdate, onTryAgain)
    }
}

/** Says that a model has another version, with the ways to get it. */
@Composable
private fun UpdateOffer(name: String, status: ModelStatus, onUpdate: (ModelVersion) -> Unit, onTryAgain: () -> Unit) {
    val update = status.update
    if (update == null && !status.rejected) return
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        val date = update?.published?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
        Text(
            when {
                update == null -> stringResource(R.string.updates_rejected)
                status.rejected -> stringResource(R.string.updates_tested, size(update.bytes))
                date != null -> stringResource(R.string.updates_available, date, size(update.bytes))
                else -> stringResource(R.string.updates_available_undated, size(update.bytes))
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (update != null) FilledTonalButton({ onUpdate(update) }) { Text(stringResource(R.string.updates_one, name)) }
            if (status.rejected) TextButton(onTryAgain) { Text(stringResource(R.string.updates_retry)) }
        }
    }
}

/** What a download is doing, or why it failed. */
@Composable
private fun DownloadProgress(download: DownloadState, onCancel: () -> Unit) {
    when (download) {
        is DownloadState.Running -> Column {
            LinearProgressIndicator({ download.percent / 100f }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(if (download.waiting) R.string.models_waiting else R.string.models_downloading, download.percent), Modifier.weight(1f))
                TextButton(onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
        DownloadState.Checking -> Column {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Text(stringResource(R.string.models_checking))
        }
        is DownloadState.Failed -> Text(stringResource(R.string.models_download_failed, explain(download.reason)), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun FreeModel(
    model: CatalogModel,
    bytes: Long,
    download: DownloadState?,
    fits: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Text(model.name, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(model.summary), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.models_facts, size(bytes), size(model.memory)),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (model.senses) Text(stringResource(R.string.models_senses), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(R.string.models_maker, model.maker, model.license),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (download != null) DownloadProgress(download, onCancel)
        if (download == null || download is DownloadState.Failed) {
            if (fits) Button(onDownload) { Text(stringResource(R.string.models_download, size(bytes))) }
            else Text(stringResource(R.string.models_needs_memory, model.phoneMemory), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ConfirmDownload(title: String, body: String, action: String, onConfirm: (wifiOnly: Boolean) -> Unit, onDismiss: () -> Unit) {
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body)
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
            TextButton({ onDismiss(); onConfirm(wifiOnly) }) { Text(action) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
