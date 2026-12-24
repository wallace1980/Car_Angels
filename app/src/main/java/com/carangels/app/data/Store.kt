package com.carangels.app.data

import android.content.Context
import androidx.core.content.edit
import com.carangels.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How many reference documents the garage can hold, over all cars together. */
enum class DocumentPlan(val limit: Int) {
    INCLUDED(50),
    PLUS(100),
    MAX(200),
}

/**
 * What the user may use. There is no payment yet: that needs products in Google Play Console. Until then only the
 * premium test user (debug builds) owns the paid options, and everyone else has [DocumentPlan.INCLUDED].
 */
class Store(context: Context, private val premium: Boolean = BuildConfig.PREMIUM_TEST_USER) {
    private val prefs = context.getSharedPreferences("store", Context.MODE_PRIVATE)

    val isPremiumTestUser get() = premium

    private val _plan = MutableStateFlow(
        DocumentPlan.entries.find { it.name == prefs.getString("plan", null) }?.takeIf(::owns)
            ?: DocumentPlan.entries.last(::owns),
    )
    val plan: StateFlow<DocumentPlan> = _plan.asStateFlow()

    fun owns(plan: DocumentPlan) = premium || plan == DocumentPlan.INCLUDED

    fun use(plan: DocumentPlan) {
        check(owns(plan))
        prefs.edit { putString("plan", plan.name) }
        _plan.value = plan
    }
}
