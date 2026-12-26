package com.carangels.app.ui.car

import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.theme.Accent
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.SiteFile
import com.carangels.app.data.WebSite
import com.carangels.app.explain
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.openLink
import com.carangels.app.web.ScanState

/** A saved website, with the button that lets the assistant look for technical files and the list of what it found. */
@Composable
fun WebSiteRow(site: WebSite, viewModel: CarViewModel, onOpenStore: () -> Unit) {
    val scans by viewModel.scans.collectAsStateWithLifecycle()
    val left by viewModel.scansLeft.collectAsStateWithLifecycle()
    val state = scans[site.id]
    val allFiles by viewModel.siteFiles.collectAsStateWithLifecycle()
    val files = allFiles[site.id].orEmpty()
    var choosing by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var deleting by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }

    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBadge(R.drawable.ic_language, Accent.BUTTER)
                Column(Modifier.weight(1f).clickable { context.openLink(site.url) }) {
                    Text(site.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (site.scannedAt == null) stringResource(R.string.website_kind)
                        else pluralStringResource(R.plurals.website_scanned, site.documentsFound, site.documentsFound),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton({ deleting = true }) { Icon(Icons.Default.Delete, stringResource(R.string.website_delete, site.name)) }
            }
            state?.let { ScanStatus(it, onOpenStore) }
            val running = scans.values.any { it.isRunning }
            if (files.isNotEmpty() && state?.isRunning != true) {
                Button({ choosing = true }, enabled = !running) {
                    Text(pluralStringResource(R.plurals.website_choose, files.size, files.size))
                }
            }
            if (state?.isRunning == true) {
                TextButton({ viewModel.cancelScan(site) }) { Text(stringResource(R.string.website_stop)) }
            } else if (left > 0) {
                val scan = @Composable { Text(stringResource(if (site.scannedAt == null) R.string.website_scan else R.string.website_scan_again)) }
                // Once there is a list, choosing from it is the main thing to do.
                if (files.isEmpty()) Button({ confirming = true }, enabled = !running) { scan() }
                else TextButton({ confirming = true }, enabled = !running) { scan() }
            } else {
                Text(stringResource(R.string.website_no_scans), style = MaterialTheme.typography.bodyMedium)
                TextButton(onOpenStore) { Text(stringResource(R.string.website_more_scans)) }
            }
        }
    }

    if (choosing) {
        SiteFilesSheet(site, files, viewModel, onOpenStore, onDismiss = { choosing = false })
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.website_scan_title, site.name)) },
            text = { Text(pluralStringResource(R.plurals.website_scan_body, left, left)) },
            confirmButton = { TextButton({ confirming = false; viewModel.scan(site) }) { Text(stringResource(R.string.website_scan_start)) } },
            dismissButton = { TextButton({ confirming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (deleting) {
        ConfirmDelete(
            title = stringResource(R.string.documents_delete_title, site.name),
            body = stringResource(R.string.website_delete_body),
            onConfirm = { viewModel.deleteWebSite(site) },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun ScanStatus(state: ScanState, onOpenStore: () -> Unit) {
    when (state) {
        is ScanState.Reading -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_reading, state.pages, state.files))
        }
        ScanState.Choosing -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_choosing))
        }
        is ScanState.Found -> {
            Text(
                when {
                    state.listed == 0 -> stringResource(R.string.scan_nothing)
                    state.suitable > state.listed -> stringResource(R.string.scan_best, state.listed, state.suitable)
                    else -> stringResource(R.string.scan_found)
                },
            )
            if (state.embedded > 0) {
                Text(
                    pluralStringResource(R.plurals.scan_embedded, state.embedded, state.embedded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is ScanState.Importing -> {
            LinearProgressIndicator({ state.done.toFloat() / state.total }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_importing, state.done + 1, state.total))
        }
        is ScanState.Imported -> {
            Text(pluralStringResource(R.plurals.scan_imported, state.added, state.added))
            if (state.failed > 0) {
                Text(pluralStringResource(R.plurals.scan_import_failed, state.failed, state.failed), color = MaterialTheme.colorScheme.error)
            }
            if (state.garageFull) {
                Text(stringResource(R.string.scan_full), color = MaterialTheme.colorScheme.error)
                TextButton(onOpenStore) { Text(stringResource(R.string.documents_limit_action)) }
            }
        }
        is ScanState.Failed -> Text(stringResource(R.string.scan_failed, explain(state.reason)), color = MaterialTheme.colorScheme.error)
        ScanState.Refused -> Text(stringResource(R.string.scan_refused), color = MaterialTheme.colorScheme.error)
    }
}

/** The files a scan found. The owner imports all of them or only those they tick. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SiteFilesSheet(site: WebSite, files: List<SiteFile>, viewModel: CarViewModel, onOpenStore: () -> Unit, onDismiss: () -> Unit) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val room by viewModel.documentRoom.collectAsStateWithLifecycle()
    val imported = remember(documents) { documents.orEmpty().mapNotNull { it.sourceUrl }.toSet() }
    val available = files.filterNot { it.url in imported }
    var ticked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val chosen = available.filter { it.url in ticked }
    val context = LocalContext.current
    fun import(some: List<SiteFile>) {
        viewModel.import(site, some)
        onDismiss()
    }

    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.files_title, site.name), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.files_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
            items(files, key = { it.url }) { file ->
                val done = file.url in imported
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(done || file.url in ticked, enabled = !done, role = Role.Checkbox) { on ->
                            ticked = if (on) ticked + file.url else ticked - file.url
                        }
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    Arrangement.spacedBy(12.dp),
                    Alignment.CenterVertically,
                ) {
                    Checkbox(done || file.url in ticked, onCheckedChange = null, enabled = !done)
                    Column(Modifier.weight(1f)) {
                        Text(file.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val facts = listOfNotNull(
                            stringResource(file.kind.label),
                            file.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
                            if (done) stringResource(R.string.files_imported) else null,
                            file.page.takeIf { it.isNotBlank() && it != file.title },
                        )
                        Text(
                            facts.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // Lets the owner look at a file in the browser before it takes a place in the garage.
                    TextButton({ context.openLink(file.url) }) { Text(stringResource(R.string.files_view)) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(4.dp)) {
            if (available.size > room) {
                Text(pluralStringResource(R.plurals.files_room, room, room), color = MaterialTheme.colorScheme.error)
                TextButton(onOpenStore) { Text(stringResource(R.string.documents_limit_action)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ import(chosen) }, enabled = chosen.isNotEmpty() && room > 0) { Text(stringResource(R.string.files_import_some, chosen.size)) }
                OutlinedButton({ import(available) }, enabled = available.isNotEmpty() && room > 0) { Text(stringResource(R.string.files_import_all)) }
            }
        }
    }
}

/** @param onAdd returns false when the text is not a web address */
@Composable
fun AddWebSiteDialog(onAdd: (String) -> Boolean, onDismiss: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.website_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.website_add_body))
                OutlinedTextField(
                    address,
                    { address = it; wrong = false },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.website_address)) },
                    isError = wrong,
                    supportingText = if (wrong) ({ Text(stringResource(R.string.website_wrong)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton({ if (onAdd(address)) onDismiss() else wrong = true }, enabled = address.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
