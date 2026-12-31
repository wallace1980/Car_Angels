package com.carangels.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.res.stringResource
import com.carangels.app.R

/** One entry of a [MoreMenu]. */
class MenuAction(val label: String, val onClick: () -> Unit)

/** The things one rarely does with a document, note, service or model, behind a single button. */
@Composable
fun MoreMenu(name: String, actions: List<MenuAction>, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, enabled = enabled) { Icon(Icons.Default.MoreVert, stringResource(R.string.notes_more, name)) }
        DropdownMenu(open, { open = false }) {
            actions.forEach { DropdownMenuItem({ Text(it.label) }, { open = false; it.onClick() }) }
        }
    }
}
