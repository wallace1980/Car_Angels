package com.carangels.app.ui.car

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.WebSite
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.openLink
import com.carangels.app.web.ScanState

/** A saved website with the button that lets the assistant collect its technical PDFs. */
@Composable
fun WebSiteRow(site: WebSite, viewModel: CarViewModel, onOpenStore: () -> Unit) {
    val scans by viewModel.scans.collectAsStateWithLifecycle()
    val left by viewModel.scansLeft.collectAsStateWithLifecycle()
    val state = scans[site.id]
    val context = LocalContext.current
    var deleting by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }

    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            if (state?.isRunning == true) {
                TextButton({ viewModel.cancelScan(site) }) { Text(stringResource(R.string.website_stop)) }
            } else if (left > 0) {
                Button({ confirming = true }, enabled = scans.values.none { it.isRunning }) { Text(stringResource(R.string.website_scan)) }
            } else {
                Text(stringResource(R.string.website_no_scans), style = MaterialTheme.typography.bodyMedium)
                TextButton(onOpenStore) { Text(stringResource(R.string.website_more_scans)) }
            }
        }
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
            Text(stringResource(R.string.scan_reading, state.pages, state.pdfs))
        }
        ScanState.Choosing -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_choosing))
        }
        is ScanState.Downloading -> {
            LinearProgressIndicator({ state.done.toFloat() / state.total }, Modifier.fillMaxWidth())
            Text(stringResource(R.string.scan_downloading, state.done + 1, state.total))
        }
        is ScanState.Done -> {
            Text(
                if (state.added == 0) stringResource(R.string.scan_nothing)
                else pluralStringResource(R.plurals.scan_done, state.added, state.added),
            )
            if (state.garageFull) {
                Text(stringResource(R.string.scan_full), color = MaterialTheme.colorScheme.error)
                TextButton(onOpenStore) { Text(stringResource(R.string.documents_limit_action)) }
            } else if (state.leftOut > 0) {
                Text(
                    pluralStringResource(R.plurals.scan_left_out, state.leftOut, state.leftOut),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is ScanState.Failed -> Text(stringResource(R.string.scan_failed, state.reason), color = MaterialTheme.colorScheme.error)
        ScanState.Refused -> Text(stringResource(R.string.scan_refused), color = MaterialTheme.colorScheme.error)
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
