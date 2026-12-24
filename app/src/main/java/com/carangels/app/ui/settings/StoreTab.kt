package com.carangels.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.DocumentPlan

@Composable
fun StoreTab(viewModel: SettingsViewModel) {
    val active by viewModel.store.plan.collectAsStateWithLifecycle()
    val count by viewModel.documentCount.collectAsStateWithLifecycle()
    SettingsPage {
        if (viewModel.store.isPremiumTestUser) {
            Text(
                stringResource(R.string.store_test_user),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Heading(R.string.store_documents)
        Text(stringResource(R.string.store_documents_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator({ (count.toFloat() / active.limit).coerceAtMost(1f) }, Modifier.fillMaxWidth())
        Text(stringResource(R.string.store_used, count, active.limit))

        DocumentPlan.entries.forEach { plan ->
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    if (plan == active) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.store_plan, plan.limit), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(if (plan == DocumentPlan.INCLUDED) R.string.store_included else R.string.store_paid),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    when {
                        plan == active -> Text(stringResource(R.string.store_in_use), style = MaterialTheme.typography.labelLarge)
                        viewModel.store.owns(plan) -> Button({ viewModel.use(plan) }) { Text(stringResource(R.string.store_use)) }
                        else -> Button({}, enabled = false) { Text(stringResource(R.string.store_soon)) }
                    }
                }
            }
        }
    }
}
