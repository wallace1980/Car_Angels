package com.carangels.app.ui.car

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.carangels.app.R
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.PagePictures
import com.carangels.app.data.ReadState
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.EmptyState
import com.carangels.app.ui.rememberPage
import java.io.File

private val DOCUMENT_TYPES = arrayOf("application/pdf", "image/*", "video/*")

@Composable
fun DocumentsTab(viewModel: CarViewModel, onOpenStore: () -> Unit) {
    val documents = viewModel.documents.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments(), viewModel::addDocuments)
    val webSites by viewModel.webSites.collectAsStateWithLifecycle()
    var addingSite by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CarDocument?>(null) }
    var renaming by remember { mutableStateOf<CarDocument?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (viewModel.importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.documents_importing), Modifier.padding(16.dp))
        }
        viewModel.importErrors.forEach {
            Text(
                stringResource(R.string.documents_import_failed, it),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (viewModel.limitReached) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.documents_limit), color = MaterialTheme.colorScheme.error)
                TextButton(onOpenStore) { Text(stringResource(R.string.documents_limit_action)) }
            }
        }
        if (documents.isEmpty() && webSites.isEmpty()) {
            if (!viewModel.importing) {
                EmptyState(
                    title = stringResource(R.string.documents_empty_title),
                    body = stringResource(R.string.documents_empty_body),
                    action = stringResource(R.string.documents_add),
                    onAction = { picker.launch(DOCUMENT_TYPES) },
                    secondAction = stringResource(R.string.website_add),
                    onSecondAction = { addingSite = true },
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                        AddButton(R.string.documents_add, enabled = !viewModel.importing) { picker.launch(DOCUMENT_TYPES) }
                        AddButton(R.string.website_add) { addingSite = true }
                    }
                }
                items(webSites, key = { it.id }) { WebSiteRow(it, viewModel, onOpenStore) }
                items(documents, key = { it.id }) { document ->
                    val file = viewModel.file(document)
                    DocumentRow(document, file, viewModel.pictures, onOpen = { context.open(document, file) }, onRename = { renaming = document }, onDelete = { deleting = document })
                }
            }
        }
    }

    if (addingSite) AddWebSiteDialog(viewModel::addWebSite, onDismiss = { addingSite = false })
    renaming?.let { document ->
        RenameDialog(document, onConfirm = { viewModel.renameDocument(document, it) }, onDismiss = { renaming = null })
    }
    deleting?.let { document ->
        ConfirmDelete(
            title = stringResource(R.string.documents_delete_title, document.title),
            body = stringResource(R.string.documents_delete_body),
            onConfirm = { viewModel.deleteDocument(document) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RowScope.AddButton(@StringRes text: Int, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.weight(1f), enabled, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Icon(Icons.Default.Add, contentDescription = null)
        Text(stringResource(text), Modifier.padding(start = 4.dp), maxLines = 1)
    }
}

@Composable
private fun DocumentRow(
    document: CarDocument,
    file: File,
    pictures: PagePictures,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = stringResource(
        when (document.kind) {
            DocumentKind.PDF -> R.string.kind_pdf
            DocumentKind.IMAGE -> R.string.kind_image
            DocumentKind.VIDEO -> R.string.kind_video
        },
    )
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                Alignment.Center,
            ) {
                val first = if (document.kind == DocumentKind.IMAGE) null else rememberPage(pictures, document, page = 1, width = 160)
                if (document.kind == DocumentKind.IMAGE) {
                    AsyncImage(file, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else if (first != null) {
                    Image(first.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text(
                        kind,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        },
        supportingContent = {
            Text("$kind, ${Formatter.formatShortFileSize(LocalContext.current, document.sizeBytes)}\n${readStatus(document)}")
        },
        trailingContent = {
            Row {
                IconButton(onRename) { Icon(Icons.Default.Edit, stringResource(R.string.documents_rename)) }
                IconButton(onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.documents_delete_action)) }
            }
        },
    ) {
        Text(document.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun readStatus(document: CarDocument): String = when (document.readState) {
    ReadState.WAITING ->
        if (document.pageCount == 0) stringResource(R.string.documents_waiting)
        else stringResource(R.string.documents_reading, document.pagesRead, document.pageCount)
    ReadState.READY -> stringResource(R.string.documents_ready)
    ReadState.FAILED -> stringResource(R.string.documents_unreadable)
}

/** Photos and videos are found by their title, so a good one matters. */
@Composable
private fun RenameDialog(document: CarDocument, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(document.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.documents_rename)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (document.kind != DocumentKind.PDF) Text(stringResource(R.string.documents_rename_body))
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton({ onDismiss(); onConfirm(title.trim()) }, enabled = title.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

fun Context.open(document: CarDocument, file: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file, document.title)
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, document.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        startActivity(view)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.documents_no_viewer, Toast.LENGTH_LONG).show()
    }
}
