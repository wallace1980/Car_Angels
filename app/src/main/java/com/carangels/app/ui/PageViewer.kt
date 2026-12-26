package com.carangels.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.carangels.app.R
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.PagePictures
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads one page in the background. Null while loading, or when the page cannot be shown. */
@Composable
fun rememberPage(pictures: PagePictures, document: CarDocument, page: Int, width: Int): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, document.id, page, width) {
        value = null
        value = withContext(Dispatchers.IO) { pictures.load(document, page, width) }
    }
    return bitmap
}

@Composable
fun rememberPage(pictures: PagePictures, file: File, kind: DocumentKind, page: Int, width: Int): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, file, page, width) { value = withContext(Dispatchers.IO) { pictures.load(file, kind, page, width) } }
    return bitmap
}

/** Anything [PageViewer] can show: a document of a car, or a generated note. */
data class ViewedFile(val title: String, val file: File, val kind: DocumentKind, val pageCount: Int)

/** A page over the whole screen. Pinch to zoom into a diagram, drag to move. */
@Composable
fun PageViewer(pictures: PagePictures, viewed: ViewedFile, startPage: Int, onOpenFile: () -> Unit, onClose: () -> Unit) {
    var page by remember { mutableIntStateOf(startPage) }
    var zoom by remember(page) { mutableFloatStateOf(1f) }
    var offset by remember(page) { mutableStateOf(Offset.Zero) }
    val bitmap by produceState<Bitmap?>(null, viewed.file, page) {
        value = null
        value = withContext(Dispatchers.IO) { pictures.load(viewed.file, viewed.kind, page, width = 2000) }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A dialog has its own window, which starts with white status icons whatever the theme.
        val view = LocalView.current
        val lightBackground = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let {
                WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = lightBackground
            }
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        viewed.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClose) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .pointerInput(page) {
                            detectTransformGestures { _, pan, change, _ ->
                                zoom = (zoom * change).coerceIn(1f, 6f)
                                val reach = Offset(size.width * (zoom - 1) / 2, size.height * (zoom - 1) / 2)
                                offset = Offset(
                                    (offset.x + pan.x).coerceIn(-reach.x, reach.x),
                                    (offset.y + pan.y).coerceIn(-reach.y, reach.y),
                                )
                            }
                        },
                    Alignment.Center,
                ) {
                    bitmap?.let {
                        Image(
                            it.asImageBitmap(),
                            contentDescription = stringResource(R.string.page_number, page),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offset.x
                                translationY = offset.y
                            },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    if (viewed.kind == DocumentKind.PDF) {
                        TextButton({ page-- }, enabled = page > 1) { Text(stringResource(R.string.page_previous)) }
                        Text(stringResource(R.string.page_of, page, viewed.pageCount))
                        TextButton({ page++ }, enabled = page < viewed.pageCount) { Text(stringResource(R.string.page_next)) }
                    } else {
                        Text(viewed.title, Modifier.weight(1f).padding(16.dp), Color.Unspecified, maxLines = 1)
                        TextButton(onOpenFile) { Text(stringResource(R.string.page_open)) }
                    }
                }
            }
        }
    }
}
