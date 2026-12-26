package com.carangels.app

import android.app.UiModeManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** @param mode what Android calls it */
enum class ThemeMode(@StringRes val label: Int, val mode: Int) {
    PHONE(R.string.theme_phone, UiModeManager.MODE_NIGHT_AUTO),
    LIGHT(R.string.theme_light, UiModeManager.MODE_NIGHT_NO),
    DARK(R.string.theme_dark, UiModeManager.MODE_NIGHT_YES),
}

/**
 * Light or dark. Android keeps the choice and already uses it for the start screen, but it does not tell the app what
 * was chosen, so the app stores it too.
 */
class ThemeSetting(private val app: Context) {
    private val prefs = app.getSharedPreferences("theme", Context.MODE_PRIVATE)
    private val _choice = MutableStateFlow(ThemeMode.entries.find { it.name == prefs.getString(CHOICE, null) } ?: ThemeMode.PHONE)
    val choice: StateFlow<ThemeMode> = _choice.asStateFlow()

    fun choose(mode: ThemeMode) {
        prefs.edit { putString(CHOICE, mode.name) }
        _choice.value = mode
        app.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode.mode)
    }

    private companion object {
        const val CHOICE = "choice"
    }
}
