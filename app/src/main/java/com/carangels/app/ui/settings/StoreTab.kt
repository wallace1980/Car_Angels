package com.carangels.app.ui.settings

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.Plan
import com.carangels.app.data.Store

@Composable
fun StoreTab(viewModel: SettingsViewModel) {
    val store = viewModel.store
    val documents by viewModel.documentCount.collectAsStateWithLifecycle()
    val conversations by viewModel.conversationCount.collectAsStateWithLifecycle()
    SettingsPage {
        if (store.isPremiumTestUser) {
            Text(
                stringResource(R.string.store_test_user),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        PlanOption(store, store.documents, documents, R.string.store_documents, R.string.store_documents_body, R.string.store_plan)
        PlanOption(
            store, store.conversations, conversations,
            R.string.store_conversations, R.string.store_conversations_body, R.string.store_conversations_plan,
        )
        SiteScans(store)
    }
}

/** An option with levels, of which one is in use. */
@Composable
private fun <P : Plan> PlanOption(
    store: Store,
    choice: Store.Choice<P>,
    count: Int,
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes level: Int,
) {
    val active by choice.active.collectAsStateWithLifecycle()
    Heading(title)
    Text(stringResource(body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator({ (count.toFloat() / active.limit).coerceAtMost(1f) }, Modifier.fillMaxWidth())
    Text(stringResource(R.string.store_used, count, active.limit))
    choice.levels.forEach { plan ->
        Offer(
            title = stringResource(level, plan.limit),
            body = stringResource(if (plan.isFree) R.string.store_included else R.string.store_paid),
            highlighted = plan == active,
        ) {
            when {
                plan == active -> Text(stringResource(R.string.store_in_use), style = MaterialTheme.typography.labelLarge)
                store.owns(plan) -> Button({ choice.use(plan) }) { Text(stringResource(R.string.store_use)) }
                else -> NotOnSale()
            }
        }
    }
}

/** Website scans, bought in packs and used up one by one. */
@Composable
private fun SiteScans(store: Store) {
    val left by store.siteScans.collectAsStateWithLifecycle()
    Heading(R.string.store_scans)
    Text(stringResource(R.string.store_scans_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(pluralStringResource(R.plurals.store_scans_left, left, left))
    Store.SITE_SCAN_PACKS.forEach { count ->
        Offer(pluralStringResource(R.plurals.store_scans_pack, count, count), stringResource(R.string.store_paid)) {
            if (store.canAddSiteScans) Button({ store.addSiteScans(count) }) { Text(stringResource(R.string.store_add)) } else NotOnSale()
        }
    }
}

@Composable
private fun NotOnSale() = Button({}, enabled = false) { Text(stringResource(R.string.store_soon)) }

@Composable
private fun Offer(title: String, body: String, highlighted: Boolean = false, action: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
            action()
        }
    }
}
