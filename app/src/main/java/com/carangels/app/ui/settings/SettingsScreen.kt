package com.carangels.app.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.ui.BackButton
import com.carangels.app.ui.PillTab
import com.carangels.app.ui.PillTabs
import com.carangels.app.ui.TabContent
import com.carangels.app.ui.theme.Accent

enum class SettingsTab(@StringRes val label: Int, @DrawableRes val icon: Int, val accent: Accent) {
    MODELS(R.string.settings_models, R.drawable.ic_memory, Accent.LAVENDER),
    STORE(R.string.settings_store, R.drawable.ic_storefront, Accent.PEACH),
    APPEARANCE(R.string.settings_appearance, R.drawable.ic_palette, Accent.BUTTER),
    LANGUAGE(R.string.settings_language, R.drawable.ic_translate, Accent.SKY),
    PHONE(R.string.settings_phone, R.drawable.ic_smartphone, Accent.SAGE),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, startTab: SettingsTab, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(startTab) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.settings_title)) }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PillTabs(SettingsTab.entries.map { PillTab(it.label, it.icon, it.accent) }, tab.ordinal) { tab = SettingsTab.entries[it] }
            TabContent(tab.ordinal, Modifier.weight(1f)) { shown ->
                when (SettingsTab.entries[shown]) {
                    SettingsTab.MODELS -> ModelsTab(viewModel)
                    SettingsTab.STORE -> StoreTab(viewModel)
                    SettingsTab.APPEARANCE -> AppearanceTab(viewModel.theme)
                    SettingsTab.LANGUAGE -> LanguageTab(viewModel.language)
                    SettingsTab.PHONE -> PhoneTab(viewModel)
                }
            }
        }
    }
}

@Composable
fun SettingsPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Heading(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
}
