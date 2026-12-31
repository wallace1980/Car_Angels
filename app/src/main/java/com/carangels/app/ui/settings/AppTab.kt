package com.carangels.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R

/** How the app looks and speaks. What is only good to know is folded away below. */
@Composable
fun AppTab(viewModel: SettingsViewModel) {
    val readAloud by viewModel.readAloud.collectAsStateWithLifecycle()
    SettingsPage {
        ThemeChoice(viewModel.theme)
        LanguageChoice(viewModel.language)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(readAloud, role = Role.Switch, onValueChange = viewModel::setReadAloud),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_read_aloud), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.settings_read_aloud_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(readAloud, onCheckedChange = null)
        }
        Column {
            HorizontalDivider()
            Folded(R.string.privacy_title) { Text(stringResource(R.string.privacy_body)) }
            HorizontalDivider()
            Folded(R.string.settings_details) { PhoneDetails(viewModel) }
            HorizontalDivider()
        }
    }
}

/** A heading that shows its content after a tap. */
@Composable
private fun Folded(@StringRes title: Int, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val turn = { open = !open; true }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 56.dp).semantics { if (open) collapse(action = turn) else expand(action = turn) },
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        if (open) Column(Modifier.padding(bottom = 16.dp)) { content() }
    }
}
