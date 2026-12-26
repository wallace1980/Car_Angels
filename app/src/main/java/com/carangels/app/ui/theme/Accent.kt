package com.carangels.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** The colours of one pastel in the current mode. */
class AccentColors(
    /** The pastel itself, for areas. */
    val container: Color,
    /** Text and icons on [container]. */
    val ink: Color,
    /** The stronger tone of the same colour, for marks and borders. Never for text. */
    val strong: Color,
)

/**
 * The pastels of the app. Each part of a car's screen and each car has one, so the owner always sees where they are.
 * They only decorate: every meaning also has a word or an icon.
 */
enum class Accent(private val light: AccentColors, private val dark: AccentColors) {
    SKY(
        AccentColors(Color(0xFFD6E6F7), Color(0xFF1D3A57), Color(0xFF5B8DBE)),
        AccentColors(Color(0xFF2A3F55), Color(0xFFD3E5F8), Color(0xFF8FB8E0)),
    ),
    PEACH(
        AccentColors(Color(0xFFFBE0D0), Color(0xFF552D17), Color(0xFFD08A62)),
        AccentColors(Color(0xFF533829), Color(0xFFFCE0D0), Color(0xFFEDB08F)),
    ),
    SAGE(
        AccentColors(Color(0xFFD3EADB), Color(0xFF1D4230), Color(0xFF5E9E7C)),
        AccentColors(Color(0xFF294638), Color(0xFFD2EEDD), Color(0xFF8FCBA9)),
    ),
    LAVENDER(
        AccentColors(Color(0xFFE3DCF5), Color(0xFF372C5C), Color(0xFF8A78C2)),
        AccentColors(Color(0xFF3C3556), Color(0xFFE5DEFA), Color(0xFFB6A6E8)),
    ),
    BUTTER(
        AccentColors(Color(0xFFF8EBC2), Color(0xFF4A3A0B), Color(0xFFC09A33)),
        AccentColors(Color(0xFF4B4021), Color(0xFFF8EBC2), Color(0xFFDFC06C)),
    ),
    ROSE(
        AccentColors(Color(0xFFF8DADF), Color(0xFF57222C), Color(0xFFC9707F)),
        AccentColors(Color(0xFF52323A), Color(0xFFFADCE1), Color(0xFFE9A3AE)),
    ),
    ;

    val colors: AccentColors
        @Composable get() = if (isDark) dark else light

    /** For printed objects such as the notes, which always have white paper. */
    val print: AccentColors get() = light

    companion object {
        /** @param index the place of the car in the garage */
        fun ofCar(index: Int): Accent = entries[index.coerceAtLeast(0) % entries.size]
    }
}

/** Whether the app shows its dark colours now. */
val isDark: Boolean
    @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f
