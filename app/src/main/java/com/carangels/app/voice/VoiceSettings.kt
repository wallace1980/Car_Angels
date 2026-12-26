package com.carangels.app.voice

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VoiceSettings(context: Context) {
    private val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val _readAloud = MutableStateFlow(prefs.getBoolean(READ_ALOUD, false))

    /** Whether new answers are read aloud. */
    val readAloud: StateFlow<Boolean> = _readAloud.asStateFlow()

    fun setReadAloud(on: Boolean) {
        prefs.edit { putBoolean(READ_ALOUD, on) }
        _readAloud.value = on
    }

    /** Someone who asks by voice expects a spoken answer. Only the owner's own choice counts more. */
    fun usedMicrophone() {
        if (!prefs.contains(READ_ALOUD)) setReadAloud(true)
    }

    /** True when the owner agreed that the phone's speech service may send the voice over the internet. */
    var onlineAllowed: Boolean
        get() = prefs.getBoolean(ONLINE, false)
        set(value) = prefs.edit { putBoolean(ONLINE, value) }

    private companion object {
        const val READ_ALOUD = "readAloud"
        const val ONLINE = "online"
    }
}
