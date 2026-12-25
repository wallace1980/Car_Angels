package com.carangels.app.data

import android.content.Context
import androidx.core.content.edit
import com.carangels.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One level of a paid option. The first level of each option is free. */
interface Plan {
    val name: String
    val ordinal: Int
    val limit: Int
    val isFree get() = ordinal == 0
}

/** How many reference documents the garage can hold, over all cars together. */
enum class DocumentPlan(override val limit: Int) : Plan { INCLUDED(50), PLUS(100), MAX(200) }

/** How many conversations with the assistant are stored, over all cars together. */
enum class ConversationPlan(override val limit: Int) : Plan { INCLUDED(5), PLUS(10), MAX(20) }

/**
 * What the user may use. There is no payment yet: that needs products in Google Play Console. Until then only the
 * premium test user (debug builds) owns the paid options, and everyone else has the free level.
 */
class Store(context: Context, private val premium: Boolean = BuildConfig.PREMIUM_TEST_USER) {
    private val prefs = context.getSharedPreferences("store", Context.MODE_PRIVATE)

    val isPremiumTestUser get() = premium

    /** The level in use for one option. */
    inner class Choice<P : Plan>(private val key: String, val levels: List<P>) {
        private val _active = MutableStateFlow(
            levels.find { it.name == prefs.getString(key, null) }?.takeIf(::owns) ?: levels.last(::owns),
        )
        val active: StateFlow<P> = _active.asStateFlow()

        fun use(level: P) {
            check(owns(level))
            prefs.edit { putString(key, level.name) }
            _active.value = level
        }
    }

    val documents = Choice("plan", DocumentPlan.entries)
    val conversations = Choice("conversationPlan", ConversationPlan.entries)

    fun owns(plan: Plan) = premium || plan.isFree

    // Website scans are used up one by one. The first is free.
    private val _siteScans = MutableStateFlow(prefs.getInt("siteScans", FREE_SITE_SCANS))
    val siteScans: StateFlow<Int> = _siteScans.asStateFlow()

    val canAddSiteScans get() = premium

    fun addSiteScans(count: Int) {
        check(canAddSiteScans)
        setSiteScans(_siteScans.value + count)
    }

    fun useSiteScan() = setSiteScans((_siteScans.value - 1).coerceAtLeast(0))

    private fun setSiteScans(count: Int) {
        prefs.edit { putInt("siteScans", count) }
        _siteScans.value = count
    }

    companion object {
        const val FREE_SITE_SCANS = 1
        val SITE_SCAN_PACKS = listOf(1, 5)
    }
}
