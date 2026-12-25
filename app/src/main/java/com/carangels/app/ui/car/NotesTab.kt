package com.carangels.app.ui.car

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.Note
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.EmptyState
import com.carangels.app.ui.PageViewer
import com.carangels.app.ui.RenameDialog
import com.carangels.app.ui.ViewedFile
import com.carangels.app.ui.openFile
import com.carangels.app.ui.shareFile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val PDF = "application/pdf"

/** The PDF notes written from this car's conversations. */
@Composable
fun NotesTab(viewModel: CarViewModel, onOpenAssistant: () -> Unit) {
    val notes = viewModel.notes.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<Note?>(null) }
    var renaming by remember { mutableStateOf<Note?>(null) }
    var deleting by remember { mutableStateOf<Note?>(null) }

    if (notes.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.notes_empty_title),
            body = stringResource(R.string.notes_empty_body),
            action = stringResource(R.string.notes_open_assistant),
            onAction = onOpenAssistant,
        )
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            items(notes, key = { it.id }) { note ->
                val file = viewModel.file(note)
                NoteRow(
                    note,
                    onOpen = { viewing = note },
                    onShare = { context.shareFile(file, "${note.title}.pdf", PDF) },
                    onOpenElsewhere = { context.openFile(file, "${note.title}.pdf", PDF) },
                    onRename = { renaming = note },
                    onDelete = { deleting = note },
                )
                HorizontalDivider()
            }
        }
    }

    viewing?.let { note ->
        PageViewer(
            pictures = viewModel.pictures,
            viewed = ViewedFile(note.title, viewModel.file(note), DocumentKind.PDF, note.pageCount),
            startPage = 1,
            onOpenFile = { context.openFile(viewModel.file(note), "${note.title}.pdf", PDF) },
            onClose = { viewing = null },
        )
    }
    renaming?.let { note ->
        RenameDialog(note.title, hint = null, onConfirm = { viewModel.renameNote(note, it) }, onDismiss = { renaming = null })
    }
    deleting?.let { note ->
        ConfirmDelete(
            title = stringResource(R.string.documents_delete_title, note.title),
            body = stringResource(R.string.notes_delete_body),
            onConfirm = { viewModel.deleteNote(note) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun NoteRow(note: Note, onOpen: () -> Unit, onShare: () -> Unit, onOpenElsewhere: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val written = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()))
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        supportingContent = { Text("$written, ${pluralStringResource(R.plurals.notes_pages, note.pageCount, note.pageCount)}") },
        trailingContent = {
            Row {
                IconButton(onShare) { Icon(Icons.Default.Share, stringResource(R.string.notes_share, note.title)) }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.notes_more, note.title)) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.notes_open_elsewhere)) }, { menu = false; onOpenElsewhere() })
                        DropdownMenuItem({ Text(stringResource(R.string.documents_rename)) }, { menu = false; onRename() })
                        DropdownMenuItem({ Text(stringResource(R.string.delete)) }, { menu = false; onDelete() })
                    }
                }
            }
        },
    ) {
        Text(note.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
