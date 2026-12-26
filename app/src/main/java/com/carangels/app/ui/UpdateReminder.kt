package com.carangels.app.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.ai.ModelUpdate
import com.carangels.app.ui.theme.Accent

/** Says that the model in use has a new version. */
@Composable
fun UpdateReminder(update: ModelUpdate, onOpen: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Accent.LAVENDER.colors
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.container).padding(start = 12.dp, end = 4.dp, top = 10.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(R.drawable.ic_system_update_alt, Accent.LAVENDER)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.updates_reminder, update.model.name), style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Text(
                stringResource(R.string.updates_size, Formatter.formatShortFileSize(LocalContext.current, update.version.bytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
            )
            Row(Modifier.align(Alignment.End)) {
                TextButton(onLater) { Text(stringResource(R.string.updates_later)) }
                TextButton(onOpen) { Text(stringResource(R.string.updates_confirm)) }
            }
        }
    }
}
