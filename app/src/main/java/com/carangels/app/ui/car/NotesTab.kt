package com.carangels.app.ui.car

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.carangels.app.data.PagePictures
import com.carangels.app.ui.pressable
import com.carangels.app.ui.rememberPage
import com.carangels.app.ui.theme.Accent
import java.io.File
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

fun Note.viewed(file: File) = ViewedFile(title, file, DocumentKind.PDF, pageCount)

fun Context.open(note: Note, file: File) = openFile(file, "${note.title}.pdf", PDF)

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
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
            items(notes, key = { it.id }) { note ->
                val file = viewModel.file(note)
                NoteRow(
                    note, file, viewModel.pictures, Modifier.animateItem(),
                    onOpen = { viewing = note },
                    onShare = { context.shareFile(file, "${note.title}.pdf", PDF) },
                    onOpenElsewhere = { context.open(note, file) },
                    onRename = { renaming = note },
                    onDelete = { deleting = note },
                )
            }
        }
    }

    viewing?.let { note ->
        PageViewer(
            pictures = viewModel.pictures,
            viewed = note.viewed(viewModel.file(note)),
            startPage = 1,
            onOpenFile = { context.open(note, viewModel.file(note)) },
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
private fun NoteRow(
    note: Note, file: File, pictures: PagePictures, modifier: Modifier,
    onOpen: () -> Unit, onShare: () -> Unit, onOpenElsewhere: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val written = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()))
    val accent = Accent.PEACH.colors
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
        Box(Modifier.size(width = 60.dp, height = 78.dp).clip(MaterialTheme.shapes.small).background(accent.container).border(1.dp, accent.container, MaterialTheme.shapes.small), Alignment.Center) {
            Icon(painterResource(R.drawable.ic_checklist), contentDescription = null, tint = accent.ink)
            rememberPage(pictures, file, DocumentKind.PDF, page = 1, width = 180)?.let {
                Image(it.asImageBitmap(), contentDescription = null, Modifier.fillMaxSize(), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(
                "$written, ${pluralStringResource(R.plurals.notes_pages, note.pageCount, note.pageCount)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
}
