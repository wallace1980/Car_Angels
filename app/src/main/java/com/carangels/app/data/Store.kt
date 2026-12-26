package com.carangels.app.data

import android.content.Context
import androidx.core.content.edit
import com.carangels.app.BuildConfig
import com.carangels.app.billing.Product
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One level of a paid option. The first level of each option is free. */
interface Plan {
    val name: String
    val limit: Int

    /** What to buy for this level. Null for the free level. */
    val product: Product?

    /** What an owner of the level below pays instead: only the difference. */
    val upgrade: Product?

    val isFree get() = product == null
}

/** For a level without a limit. */
const val UNLIMITED = Int.MAX_VALUE

/** How many cars the garage can hold. */
enum class CarPlan(override val limit: Int, override val product: Product? = null, override val upgrade: Product? = null) : Plan {
    INCLUDED(2), PLUS(10, Product.CARS_10), MAX(UNLIMITED, Product.CARS_UNLIMITED, Product.CARS_UPGRADE)
}

/** How many reference documents the garage can hold, over all cars together. */
enum class DocumentPlan(override val limit: Int, override val product: Product? = null, override val upgrade: Product? = null) : Plan {
    INCLUDED(50), PLUS(100, Product.DOCUMENTS_100), MAX(200, Product.DOCUMENTS_200, Product.DOCUMENTS_UPGRADE)
}

/** How many conversations with the assistant are stored, over all cars together. */
enum class ConversationPlan(override val limit: Int, override val product: Product? = null, override val upgrade: Product? = null) : Plan {
    INCLUDED(5), PLUS(10, Product.CONVERSATIONS_10), MAX(20, Product.CONVERSATIONS_20, Product.CONVERSATIONS_UPGRADE)
}

/**
 * What the user may use. Google Play is the source of truth: [setOwned] receives what the Google account owns. The last
 * answer is kept, so paid options also work without a connection.
 *
 * The premium test user (debug builds) owns everything and can switch between the levels to try them.
 */
class Store(context: Context, private val premium: Boolean = BuildConfig.PREMIUM_TEST_USER, file: String = "store") {
    private val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)

    val isPremiumTestUser get() = premium

    private val _owned = MutableStateFlow(prefs.getStringSet(OWNED, null).orEmpty().mapNotNull(Product::of).toSet())
    val owned: StateFlow<Set<Product>> = _owned.asStateFlow()

    /** The level in use for one option. */
    inner class Choice<P : Plan>(private val key: String, val levels: List<P>) {
        private val _active = MutableStateFlow(current())
        val active: StateFlow<P> = _active.asStateFlow()

        private fun current(): P {
            // Only the test user can go back to a lower level. Everyone else always has the best level they paid for.
            val chosen = if (premium) levels.find { it.name == prefs.getString(key, null) } else null
            return chosen ?: levels.last(::owns)
        }

        fun use(level: P) {
            check(premium)
            prefs.edit { putString(key, level.name) }
            refresh()
        }

        fun refresh() {
            _active.value = current()
        }

        /** The product that leads to [level], or null when there is nothing to buy. */
        fun productFor(level: P): Product? {
            if (owns(level) || levels.indexOf(level) < levels.indexOfLast(::owns)) return null
            val below = levels.getOrNull(levels.indexOf(level) - 1)
            return level.upgrade?.takeIf { below != null && !below.isFree && owns(below) } ?: level.product
        }

        // An upgrade only counts together with the level it was bought for, which may have been paid back.
        fun owns(level: P): Boolean {
            if (premium || level.isFree) return true
            val below = levels.getOrNull(levels.indexOf(level) - 1)?.product
            return level.product in _owned.value || (level.upgrade != null && level.upgrade in _owned.value && below in _owned.value)
        }
    }

    val cars = Choice("carPlan", CarPlan.entries)
    val documents = Choice("plan", DocumentPlan.entries)
    val conversations = Choice("conversationPlan", ConversationPlan.entries)

    /**
     * Opens and closes the paid levels. What is already stored stays when a level ends, for example after a refund; only
     * adding more is limited.
     *
     * @param complete false when [products] are only new purchases, not everything the account owns
     */
    fun setOwned(products: Set<Product>, complete: Boolean) {
        val lasting = products.filterNot { it.isUsedUp }.toSet()
        synchronized(this) {
            _owned.value = if (complete) lasting else _owned.value + lasting
            prefs.edit { putStringSet(OWNED, _owned.value.map { it.id }.toSet()) }
        }
        listOf(cars, documents, conversations).forEach { it.refresh() }
    }

    // Website scans are used up one by one. The first is free.
    private val _siteScans = MutableStateFlow(prefs.getInt(SCANS, FREE_SITE_SCANS))
    val siteScans: StateFlow<Int> = _siteScans.asStateFlow()

    /** Free scans for the test user. */
    fun addTestScans(count: Int) {
        check(premium)
        changeScans(count)
    }

    /**
     * Adds bought scans once per [purchase], however often Google Play reports it. The number and the purchase are
     * stored in one step, so closing the app in between cannot lose or double them.
     */
    fun addBoughtScans(purchase: String, count: Int) = synchronized(this) {
        val counted = prefs.getStringSet(COUNTED, null).orEmpty()
        if (purchase in counted) return@synchronized
        val total = _siteScans.value + count
        prefs.edit(commit = true) { putInt(SCANS, total).putStringSet(COUNTED, counted + purchase) }
        _siteScans.value = total
    }

    fun useSiteScan() = changeScans(-1)

    private fun changeScans(by: Int) = synchronized(this) {
        val total = (_siteScans.value + by).coerceAtLeast(0)
        prefs.edit { putInt(SCANS, total) }
        _siteScans.value = total
    }

    companion object {
        const val FREE_SITE_SCANS = 1
        private const val SCANS = "siteScans"
        private const val OWNED = "owned"
        private const val COUNTED = "countedPurchases"
    }
}
