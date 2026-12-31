package com.carangels.app.ui.settings

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.billing.PlayBilling
import com.carangels.app.billing.Product
import com.carangels.app.data.Plan
import com.carangels.app.data.Store
import com.carangels.app.data.UNLIMITED
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.theme.Accent

@Composable
fun StoreTab(viewModel: SettingsViewModel) {
    val store = viewModel.store
    val billing = viewModel.billing
    val cars by viewModel.carCount.collectAsStateWithLifecycle()
    val documents by viewModel.documentCount.collectAsStateWithLifecycle()
    val conversations by viewModel.conversationCount.collectAsStateWithLifecycle()
    val trainings by store.trainingsUsed.collectAsStateWithLifecycle()
    val message by billing.message.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose(billing::clearMessage) }

    Column {
        // Above the list, so the answer to a purchase is always in view.
        message?.let {
            val colors = MaterialTheme.colorScheme
            Text(
                stringResource(it.text),
                Modifier
                    .fillMaxWidth()
                    .background(if (it.isProblem) colors.errorContainer else colors.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = if (it.isProblem) colors.onErrorContainer else colors.onPrimaryContainer,
            )
        }
        SettingsPage {
            Text(stringResource(R.string.store_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (store.isPremiumTestUser) {
                Text(stringResource(R.string.store_test_user), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }
            PlanOption(viewModel, store.cars, cars, R.drawable.ic_garage_home, Accent.PEACH, R.string.store_cars, R.string.store_cars_body) { limit ->
                if (limit == UNLIMITED) stringResource(R.string.store_cars_unlimited) else pluralStringResource(R.plurals.garage_cars, limit, limit)
            }
            PlanOption(viewModel, store.documents, documents, R.drawable.ic_description, Accent.SKY, R.string.store_documents, R.string.store_documents_body, R.string.store_used_fullest) {
                stringResource(R.string.store_plan, it)
            }
            PlanOption(viewModel, store.conversations, conversations, R.drawable.ic_forum, Accent.LAVENDER, R.string.store_conversations, R.string.store_conversations_body) {
                stringResource(R.string.store_conversations_plan, it)
            }
            PlanOption(viewModel, store.trainings, trainings, R.drawable.ic_school, Accent.SAGE, R.string.store_trainings, R.string.store_trainings_body) { limit ->
                if (limit == UNLIMITED) stringResource(R.string.store_trainings_unlimited) else stringResource(R.string.store_trainings_plan, limit)
            }
            SiteScans(viewModel)
            Text(stringResource(R.string.store_terms), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!store.isPremiumTestUser) OutlinedButton(billing::refresh, Modifier.fillMaxWidth()) { Text(stringResource(R.string.store_restore)) }
        }
    }
}

/** An option with levels, of which one is in use. */
@Composable
private fun <P : Plan> PlanOption(
    viewModel: SettingsViewModel,
    choice: Store.Choice<P>,
    count: Int,
    @DrawableRes icon: Int,
    accent: Accent,
    @StringRes title: Int,
    @StringRes body: Int,
    @StringRes used: Int = R.string.store_used,
    level: @Composable (limit: Int) -> String,
) {
    val active by choice.active.collectAsStateWithLifecycle()
    Section(icon, accent, title, body) {
        if (active.limit != UNLIMITED) {
            LinearProgressIndicator({ (count.toFloat() / active.limit).coerceAtMost(1f) }, Modifier.fillMaxWidth(), color = accent.colors.strong, trackColor = accent.colors.container)
            Text(stringResource(used, count, active.limit), style = MaterialTheme.typography.bodyMedium)
        }
        // Read here, so the buttons change as soon as Google Play confirms a purchase.
        val owned by viewModel.store.owned.collectAsStateWithLifecycle()
        choice.levels.forEach { plan ->
            val product = remember(owned, active, plan) { choice.productFor(plan) }
            val body = when {
                plan.isFree -> stringResource(R.string.store_included)
                product != null && product == plan.upgrade -> stringResource(R.string.store_difference)
                else -> stringResource(R.string.store_once)
            }
            Offer(level(plan.limit), body, accent, highlighted = plan == active) {
                when {
                    plan == active -> Text(stringResource(R.string.store_in_use), style = MaterialTheme.typography.labelLarge)
                    viewModel.store.isPremiumTestUser -> TestButton(plan.product, viewModel.billing, R.string.store_use) { choice.use(plan) }
                    product != null -> BuyButton(product, viewModel.billing, level(plan.limit))
                }
            }
        }
    }
}

/** Website scans, bought in packs and used up one by one. */
@Composable
private fun SiteScans(viewModel: SettingsViewModel) {
    val store = viewModel.store
    val left by store.siteScans.collectAsStateWithLifecycle()
    Section(R.drawable.ic_travel_explore, Accent.BUTTER, R.string.store_scans, R.string.store_scans_body) {
        Text(pluralStringResource(R.plurals.store_scans_left, left, left), style = MaterialTheme.typography.bodyMedium)
        Product.entries.filter { it.scans > 0 }.forEach { pack ->
            val title = pluralStringResource(R.plurals.store_scans_pack, pack.scans, pack.scans)
            Offer(title, stringResource(R.string.store_used_up), Accent.BUTTER) {
                if (store.isPremiumTestUser) TestButton(pack, viewModel.billing, R.string.store_add) { store.addTestScans(pack.scans) }
                else BuyButton(pack, viewModel.billing, title)
            }
        }
    }
}

@Composable
private fun price(product: Product, billing: PlayBilling): String {
    val prices by billing.prices.collectAsStateWithLifecycle()
    return prices[product] ?: product.listPrice(LocalConfiguration.current.locales[0])
}

@Composable
private fun BuyButton(product: Product, billing: PlayBilling, title: String) {
    val activity: Activity = LocalActivity.current ?: return
    val price = price(product, billing)
    val description = stringResource(R.string.store_buy, title, price)
    Button({ billing.buy(activity, product) }, Modifier.semantics { contentDescription = description }) { Text(price) }
}

/** The test user pays nothing, but sees the price an owner would pay. */
@Composable
private fun TestButton(product: Product?, billing: PlayBilling, @StringRes text: Int, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        product?.let { Text(price(it, billing), style = MaterialTheme.typography.titleMedium) }
        Button(onClick) { Text(stringResource(text)) }
    }
}

@Composable
private fun Section(@DrawableRes icon: Int, accent: Accent, @StringRes title: Int, @StringRes body: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(16.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, accent, size = 48.dp)
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}

@Composable
private fun Offer(title: String, body: String, accent: Accent, highlighted: Boolean = false, action: @Composable () -> Unit) {
    val colors = accent.colors
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (highlighted) Modifier.background(colors.container) else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        val ink = if (highlighted) colors.ink else MaterialTheme.colorScheme.onSurface
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ink)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = ink)
        }
        action()
    }
}
