package com.carangels.app.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.carangels.app.AppLanguage
import com.carangels.app.LanguageSetting
import com.carangels.app.R

@Composable
fun LanguageTab(setting: LanguageSetting) {
    val activity = LocalActivity.current
    SettingsPage {
        Heading(R.string.language_title)
        LanguageList(setting.current) { language -> activity?.let { setting.choose(language, it) } }
        Text(
            stringResource(R.string.language_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Asked once, at the first start. The phone's own language is chosen in advance. */
@Composable
fun LanguageQuestion(setting: LanguageSetting) {
    val activity = LocalActivity.current ?: return
    var asking by rememberSaveable { mutableStateOf(!setting.wasAsked) }
    var chosen by rememberSaveable { mutableStateOf(setting.current) }
    if (!asking) return
    fun finish() {
        asking = false
        setting.choose(chosen, activity)
    }
    AlertDialog(
        onDismissRequest = ::finish,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                LanguageList(chosen) { chosen = it }
                Text(stringResource(R.string.language_later), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(::finish) { Text(stringResource(R.string.ok)) } },
    )
}

@Composable
private fun LanguageList(selected: AppLanguage, onChoose: (AppLanguage) -> Unit) {
    Column(Modifier.selectableGroup()) {
        AppLanguage.entries.forEach { language ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(language == selected, role = Role.RadioButton) { onChoose(language) },
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                RadioButton(language == selected, onClick = null)
                Text(language.ownName, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
