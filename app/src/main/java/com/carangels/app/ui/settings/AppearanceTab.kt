package com.carangels.app.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ThemeMode
import com.carangels.app.ThemeSetting
import com.carangels.app.ui.RoadScene

/** Light, dark, or whatever the phone uses. The change shows at once in the picture below. */
@Composable
fun AppearanceTab(theme: ThemeSetting) {
    val choice by theme.choice.collectAsStateWithLifecycle()
    SettingsPage {
        Heading(R.string.theme_title)
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(12.dp)) {
            ThemeMode.entries.forEach { mode ->
                val colors = MaterialTheme.colorScheme
                val chosen = mode == choice
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .border(if (chosen) 2.dp else 1.dp, if (chosen) colors.primary else colors.outlineVariant, MaterialTheme.shapes.medium)
                        .selectable(chosen, role = Role.RadioButton) { theme.choose(mode) }
                        .padding(vertical = 16.dp, horizontal = 8.dp),
                    Arrangement.spacedBy(8.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(mode.icon), contentDescription = null, Modifier.size(28.dp), tint = if (chosen) colors.primary else colors.onSurfaceVariant)
                    Text(stringResource(mode.label), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
        RoadScene(Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.large), carAt = 0.5f)
        Text(stringResource(R.string.theme_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@get:DrawableRes
private val ThemeMode.icon: Int
    get() = when (this) {
        ThemeMode.PHONE -> R.drawable.ic_contrast
        ThemeMode.LIGHT -> R.drawable.ic_light_mode
        ThemeMode.DARK -> R.drawable.ic_dark_mode
    }
