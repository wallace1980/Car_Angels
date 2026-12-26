package com.carangels.app.ai

import android.content.Context
import androidx.core.content.edit

class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai", Context.MODE_PRIVATE)

    /** The accelerator the user picked, or null for automatic. */
    var choice: Accelerator?
        get() = prefs.getString("choice", null)?.let(Accelerator::valueOf)
        set(value) = prefs.edit { putString("choice", value?.name) }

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

    private fun Set<Accelerator>.names() = map { it.name }.toSet()
}
