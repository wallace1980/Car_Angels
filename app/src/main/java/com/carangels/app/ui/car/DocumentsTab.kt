package com.carangels.app.ui.car

import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.ui.MenuAction
import com.carangels.app.ui.MoreMenu
import androidx.compose.ui.res.painterResource
import com.carangels.app.ui.pressable
import com.carangels.app.ui.theme.Accent
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.carangels.app.R
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.DocumentStudy
import com.carangels.app.data.PagePictures
import com.carangels.app.data.ReadState
import com.carangels.app.explain
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.EmptyState
import com.carangels.app.ui.RenameDialog
import com.carangels.app.ui.ViewedFile
import com.carangels.app.ui.openFile
import com.carangels.app.ui.rememberPage
import java.io.File

private val DOCUMENT_TYPES = arrayOf("application/pdf", "image/*", "video/*")

/** What the owner gave the assistant to read, and on a second page what it wrote from it. */
@Composable
fun DocumentsTab(viewModel: CarViewModel, notes: Boolean, onNotes: (Boolean) -> Unit, onOpenStore: () -> Unit, onOpenModels: () -> Unit, onOpenAssistant: () -> Unit) {
    val written = viewModel.notes.collectAsStateWithLifecycle().value.orEmpty().size
    Column(Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val names = listOf(stringResource(R.string.documents_page), stringResource(R.string.car_tab_notes) + if (written > 0) " ($written)" else "")
            names.forEachIndexed { index, name ->
                SegmentedButton(notes == (index == 1), { onNotes(index == 1) }, SegmentedButtonDefaults.itemShape(index, names.size), icon = {}) {
                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (notes) NotesPage(viewModel, onOpenAssistant) else References(viewModel, onOpenStore, onOpenModels)
    }
}

@Composable
private fun References(viewModel: CarViewModel, onOpenStore: () -> Unit, onOpenModels: () -> Unit) {
    val documents = viewModel.documents.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments(), viewModel::addDocuments)
    val webSites by viewModel.webSites.collectAsStateWithLifecycle()
    val study by viewModel.study.collectAsStateWithLifecycle()
    var addingSite by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CarDocument?>(null) }
    var renaming by remember { mutableStateOf<CarDocument?>(null) }
    var only by rememberSaveable { mutableStateOf<Readiness?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (viewModel.importing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.documents_importing), Modifier.padding(16.dp))
        }
        viewModel.importErrors.forEach {
            Text(
                stringResource(R.string.documents_import_failed, explain(it)),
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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { AddMenu(!viewModel.importing, onFiles = { picker.launch(DOCUMENT_TYPES) }, onSite = { addingSite = true }) }
                if (documents.isNotEmpty()) item { ReadinessBar(documents, only, onOnly = { only = it }) { ModelStatus(viewModel, documents, onOpenModels) } }
                items(webSites, key = { it.id }) { WebSiteRow(it, viewModel, onOpenStore) }
                // A kind without documents left shows all of them again.
                val shown = documents.filter { it.readiness == only }.ifEmpty { documents }
                items(shown, key = { it.id }) { document ->
                    val file = viewModel.file(document)
                    DocumentRow(document, file, viewModel.pictures, study?.takeIf { it.documentId == document.id }, onOpen = { context.open(document, file) }, onRename = { renaming = document }, onDelete = { deleting = document }, modifier = Modifier.animateItem())
                }
            }
        }
    }

    if (addingSite) AddWebSiteDialog(viewModel::addWebSite, onDismiss = { addingSite = false })
    renaming?.let { document ->
        RenameDialog(
            document.title,
            // Photos and videos are found by their title, so a good one matters.
            hint = if (document.kind == DocumentKind.PDF) null else stringResource(R.string.documents_rename_body),
            onConfirm = { viewModel.renameDocument(document, it) },
            onDismiss = { renaming = null },
        )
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

/** One button for both ways to add something. */
@Composable
private fun AddMenu(enabled: Boolean, onFiles: () -> Unit, onSite: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        FilledTonalButton({ open = true }, Modifier.fillMaxWidth(), enabled = enabled) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(stringResource(R.string.documents_add), Modifier.padding(start = 8.dp))
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.documents_from_phone)) }, { open = false; onFiles() }, leadingIcon = { Icon(painterResource(R.drawable.ic_description), contentDescription = null) })
            DropdownMenuItem({ Text(stringResource(R.string.website_add)) }, { open = false; onSite() }, leadingIcon = { Icon(painterResource(R.drawable.ic_language), contentDescription = null) })
        }
    }
}

/** How many documents the model in use has taken into account, with the button that lets a new model do it. */
@Composable
private fun ModelStatus(viewModel: CarViewModel, documents: List<CarDocument>, onOpenModels: () -> Unit) {
    val status = viewModel.refreshStatus.collectAsStateWithLifecycle().value
    val current by viewModel.refreshing.collectAsStateWithLifecycle()
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    if (status == null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.assistant_no_model_title), Modifier.weight(1f))
            OutlinedButton(onOpenModels) { Text(stringResource(R.string.assistant_open_engine)) }
        }
        return
    }
    // What cannot be read cannot be known.
    val total = documents.count { it.readState != ReadState.FAILED }
    val known = status.known.coerceAtMost(total)
    val name = ModelCatalog.byFile(status.model)?.name ?: status.model
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val complete = known == total
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(if (complete) stringResource(R.string.refresh_all, name) else stringResource(R.string.refresh_some, name, known, total), Modifier.weight(1f))
        when {
            !complete && status.wanted -> TextButton(viewModel::stopRefresh) { Text(stringResource(R.string.assistant_stop)) }
            complete -> TextButton({ viewModel.refreshDocuments(again = true) }) { Text(stringResource(R.string.refresh_action)) }
            else -> Button({ viewModel.refreshDocuments(again = false) }) { Text(stringResource(R.string.refresh_action)) }
        }
    }
    if (!complete && status.wanted) {
        LinearProgressIndicator({ known.toFloat() / total }, Modifier.fillMaxWidth())
        val doing = current?.takeIf { it.carId == viewModel.carId }?.let { stringResource(R.string.refresh_running, it.title) } ?: stringResource(R.string.refresh_waiting)
        Text(doing, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.refresh_open), style = MaterialTheme.typography.bodySmall, color = muted)
    } else if (!complete) {
        Text(stringResource(R.string.refresh_new), style = MaterialTheme.typography.bodyMedium, color = muted)
    }
}

@get:StringRes
val DocumentKind.label: Int
    get() = when (this) {
        DocumentKind.PDF -> R.string.kind_pdf
        DocumentKind.IMAGE -> R.string.kind_image
        DocumentKind.VIDEO -> R.string.kind_video
    }

val DocumentKind.icon: Int
    get() = when (this) {
        DocumentKind.PDF -> R.drawable.ic_picture_as_pdf
        DocumentKind.IMAGE -> R.drawable.ic_image
        DocumentKind.VIDEO -> R.drawable.ic_videocam
    }

val DocumentKind.accent: Accent
    get() = when (this) {
        DocumentKind.PDF -> Accent.SKY
        DocumentKind.IMAGE -> Accent.SAGE
        DocumentKind.VIDEO -> Accent.ROSE
    }

@Composable
private fun DocumentRow(
    document: CarDocument,
    file: File,
    pictures: PagePictures,
    study: DocumentStudy.Progress?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = stringResource(document.kind.label)
    val accent = document.kind.accent.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .pressable(MaterialTheme.shapes.medium, onOpen)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 60.dp, height = 72.dp).clip(MaterialTheme.shapes.small).background(accent.container).border(1.dp, accent.container, MaterialTheme.shapes.small), Alignment.Center) {
            Icon(painterResource(document.kind.icon), contentDescription = null, tint = accent.ink)
            if (document.kind == DocumentKind.IMAGE) {
                AsyncImage(file, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                rememberPage(pictures, document, page = 1, width = 180)?.let {
                    Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
                }
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(document.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "$kind, ${Formatter.formatShortFileSize(LocalContext.current, document.sizeBytes)}\n${readStatus(document, study)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (study != null) LinearProgressIndicator({ (study.done + 0.5f) / study.all.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 4.dp, end = 12.dp))
            if (document.readState == ReadState.WAITING && document.pageCount > 0) {
                LinearProgressIndicator({ document.pagesRead.toFloat() / document.pageCount }, Modifier.fillMaxWidth().padding(top = 4.dp, end = 12.dp))
            }
        }
        MoreMenu(document.title, listOf(MenuAction(stringResource(R.string.documents_rename), onRename), MenuAction(stringResource(R.string.delete), onDelete)))
    }
}

@Composable
private fun readStatus(document: CarDocument, study: DocumentStudy.Progress?): String = when (document.readState) {
    ReadState.WAITING ->
        if (document.pageCount == 0) stringResource(R.string.documents_waiting)
        else stringResource(R.string.documents_reading, document.pagesRead, document.pageCount)
    ReadState.READY -> when {
        study != null -> stringResource(if (document.kind == DocumentKind.VIDEO) R.string.documents_watching else R.string.documents_looking, study.done + 1, study.all)
        document.kind == DocumentKind.PDF -> stringResource(R.string.documents_ready)
        document.studied -> stringResource(R.string.documents_understood)
        // Without such a model a video is only found by its title and the words in its picture.
        else -> stringResource(R.string.documents_needs_senses)
    }
    ReadState.FAILED -> stringResource(R.string.documents_unreadable)
}

fun CarDocument.viewed(file: File) = ViewedFile(title, file, kind, pageCount)

fun Context.open(document: CarDocument, file: File) = openFile(file, document.title, document.mimeType)
