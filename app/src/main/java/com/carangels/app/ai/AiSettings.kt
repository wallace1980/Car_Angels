package com.carangels.app.ai

import android.content.Context
import androidx.core.content.edit

class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)

    init {
        // Until version 0.6 the owner could choose the accelerator.
        if ("choice" in prefs) prefs.edit { remove("choice") }
    }

    /** Name of the last model that loaded, so the assistant can bring it back. */
    var lastModel: String?
        get() = prefs.getString("lastModel", null)
        set(value) = prefs.edit { putString("lastModel", value) }

    /**
     * A faulty GPU or NPU driver can kill the whole app, which no try/catch can stop. Each attempt is noted on disk
     * first and cleared when it returns, so anything still noted at the next launch is known to have crashed.
     */
    var crashed: Set<Accelerator> =
        prefs.getStringSet("attempts", emptySet()).orEmpty().map(Accelerator::valueOf).toSet() - Accelerator.CPU
        private set

    fun beginAttempt(accelerator: Accelerator) =
        prefs.edit(commit = true) { putStringSet("attempts", (crashed + accelerator).names()) }

    fun endAttempt(accelerator: Accelerator) {
        crashed = crashed - accelerator
        prefs.edit(commit = true) { putStringSet("attempts", crashed.names()) }
    }

    /** For a crash that was the fault of a new model version, not of the driver. */
    fun forgetCrashes() {
        crashed = emptySet()
        prefs.edit { remove("attempts") }
    }

    /** How long [model] took to start on [accelerator] last time, or null. */
    fun loadTime(model: String, accelerator: Accelerator): Long? =
        prefs.getLong("load/$model/$accelerator", 0).takeIf { it > 0 }

    fun setLoadTime(model: String, accelerator: Accelerator, ms: Long) = prefs.edit { putLong("load/$model/$accelerator", ms) }

    /** What earlier answers of [model] measured. */
    fun speeds(model: String): Map<Accelerator, Speed> = Accelerator.entries.mapNotNull { accelerator ->
        val (read, write) = prefs.getString("speed/$model/$accelerator", null)?.split(' ')?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 2 } ?: return@mapNotNull null
        accelerator to Speed(read, write)
    }.toMap()

    fun addSpeed(model: String, accelerator: Accelerator, measured: Speed) {
        val speed = speeds(model)[accelerator]?.with(measured) ?: measured
        prefs.edit { putString("speed/$model/$accelerator", "${speed.readMs} ${speed.writeMs}") }
    }

    /** A new version of a model can be faster or slower. */
    fun forgetSpeed(model: String) = prefs.edit { Accelerator.entries.forEach { remove("speed/$model/$it"); remove("load/$model/$it") } }

    private fun Set<Accelerator>.names() = map { it.name }.toSet()
}
