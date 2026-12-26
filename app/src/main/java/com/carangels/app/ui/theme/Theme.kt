package com.carangels.app.ui.theme

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carangels.app.R

// Calm greys with a little blue, so the pastels of Accent stand out without shouting.
private val Light = lightColorScheme(
    primary = Color(0xFF2E6E62),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE8DF),
    onPrimaryContainer = Color(0xFF0E3B33),
    secondary = Color(0xFF4B6387),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E4F5),
    onSecondaryContainer = Color(0xFF1D3350),
    tertiary = Color(0xFF8F523B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBE1D4),
    onTertiaryContainer = Color(0xFF4E2615),
    error = Color(0xFFAE3A3A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DAD7),
    onErrorContainer = Color(0xFF5A1717),
    background = Color(0xFFF4F6F8),
    onBackground = Color(0xFF1E2428),
    surface = Color(0xFFF4F6F8),
    onSurface = Color(0xFF1E2428),
    surfaceVariant = Color(0xFFE1E6EA),
    onSurfaceVariant = Color(0xFF525D66),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceContainer = Color(0xFFEDF1F4),
    surfaceContainerHigh = Color(0xFFE7ECF0),
    surfaceContainerHighest = Color(0xFFDFE5EA),
    outline = Color(0xFF75818A),
    outlineVariant = Color(0xFFCDD5DB),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9AD6C6),
    onPrimary = Color(0xFF07332B),
    primaryContainer = Color(0xFF24534A),
    onPrimaryContainer = Color(0xFFCFEFE5),
    secondary = Color(0xFFAFC8EC),
    onSecondary = Color(0xFF16304F),
    secondaryContainer = Color(0xFF30435E),
    onSecondaryContainer = Color(0xFFDAE6FA),
    tertiary = Color(0xFFF2BDA4),
    onTertiary = Color(0xFF4A2313),
    tertiaryContainer = Color(0xFF633B2A),
    onTertiaryContainer = Color(0xFFFFE0D2),
    error = Color(0xFFF4B3AE),
    onError = Color(0xFF5A1717),
    errorContainer = Color(0xFF6E2C2B),
    onErrorContainer = Color(0xFFFBDCD9),
    background = Color(0xFF12171B),
    onBackground = Color(0xFFE4E9EC),
    surface = Color(0xFF12171B),
    onSurface = Color(0xFFE4E9EC),
    surfaceVariant = Color(0xFF323C44),
    onSurfaceVariant = Color(0xFFB3BDC4),
    surfaceContainerLowest = Color(0xFF1D242A),
    surfaceContainerLow = Color(0xFF182024),
    surfaceContainer = Color(0xFF20282E),
    surfaceContainerHigh = Color(0xFF283138),
    surfaceContainerHighest = Color(0xFF323C44),
    outline = Color(0xFF87929A),
    outlineVariant = Color(0xFF3A454D),
)

/** Jost, a free typeface after the geometric lettering of 1920s car advertisements. Only for titles and labels. */
@OptIn(ExperimentalTextApi::class)
private fun jost(weight: FontWeight) = Font(R.font.jost, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Jost = FontFamily(jost(FontWeight.Medium), jost(FontWeight.SemiBold), jost(FontWeight.Bold))

private val Type = Typography().run {
    fun TextStyle.titled(weight: FontWeight = FontWeight.SemiBold) = copy(fontFamily = Jost, fontWeight = weight)
    copy(
        displaySmall = displaySmall.titled(),
        headlineLarge = headlineLarge.titled(),
        headlineMedium = headlineMedium.titled(),
        headlineSmall = headlineSmall.titled(),
        titleLarge = titleLarge.titled(),
        titleMedium = titleMedium.titled(),
        titleSmall = titleSmall.titled(),
        labelLarge = labelLarge.titled(FontWeight.Medium),
    )
}

private val Rounded = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun CarAngelsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity
    // The activity is not restarted for a new mode, so the icons of the status bar are changed here.
    LaunchedEffect(dark) {
        val clear = AndroidColor.TRANSPARENT
        activity?.enableEdgeToEdge(SystemBarStyle.auto(clear, clear) { dark }, SystemBarStyle.auto(clear, clear) { dark })
    }
    MaterialTheme(
        colorScheme = (if (dark) Dark else Light).fading(),
        shapes = Rounded,
        typography = Type,
        content = content,
    )
}

/** Moves the large areas softly from one mode to the other. */
@Composable
private fun ColorScheme.fading(): ColorScheme {
    val background by animateColorAsState(background, tween(450), label = "background")
    val card by animateColorAsState(surfaceContainerLowest, tween(450), label = "card")
    return copy(background = background, surface = background, surfaceContainerLowest = card)
}
