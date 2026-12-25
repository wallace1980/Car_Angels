package com.carangels.app.ui.settings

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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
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

enum class SettingsTab(@StringRes val label: Int) {
    MODELS(R.string.settings_models),
    STORE(R.string.settings_store),
    LANGUAGE(R.string.settings_language),
    PHONE(R.string.settings_phone),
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
            PrimaryScrollableTabRow(tab.ordinal, edgePadding = 0.dp) {
                SettingsTab.entries.forEach {
                    Tab(tab == it, { tab = it }, text = { Text(stringResource(it.label)) })
                }
            }
            when (tab) {
                SettingsTab.MODELS -> ModelsTab(viewModel)
                SettingsTab.STORE -> StoreTab(viewModel)
                SettingsTab.LANGUAGE -> LanguageTab(viewModel.language)
                SettingsTab.PHONE -> PhoneTab(viewModel)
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
