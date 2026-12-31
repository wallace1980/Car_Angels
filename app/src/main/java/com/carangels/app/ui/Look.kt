package com.carangels.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carangels.app.R
import com.carangels.app.ThemeMode
import com.carangels.app.ThemeSetting
import com.carangels.app.ui.theme.Accent
import com.carangels.app.ui.theme.isDark

/** One choice in [PillTabs]. */
class PillTab(@StringRes val label: Int, @DrawableRes val icon: Int, val accent: Accent)

/** How much of its usual size a tab's name keeps at least. */
private const val SMALLEST_NAME = 0.84f

/**
 * Tabs with an icon in a coloured pill and the name below. They share the width, and the names get a little smaller
 * before a word would break. Only when that is not enough, the row scrolls, and half of a tab at the edge shows that
 * there are more.
 */
@Composable
fun PillTabs(tabs: List<PillTab>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val room = maxWidth - 8.dp
    // Without the usual gap between letters, which only takes room here.
    val style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val words = tabs.flatMap { stringResource(it.label).split(' ') }
    val longest = with(LocalDensity.current) { words.maxOf { measurer.measure(it, style).size.width }.toDp() } + 2.dp
    val least = longest * SMALLEST_NAME
    val each = if (least * tabs.size <= room) room / tabs.size else room / ((room / least).toInt().coerceAtLeast(2) - 0.5f)
    val size = style.fontSize * (each / longest).coerceIn(SMALLEST_NAME, 1f)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(selected, each) {
        // The chosen tab in the middle, as far as the row goes.
        scroll.animateScrollTo(with(density) { (each * (selected + 0.5f) - room / 2).roundToPx() }.coerceAtLeast(0))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).selectableGroup().padding(horizontal = 4.dp, vertical = 8.dp)) {
        tabs.forEachIndexed { index, tab ->
            val chosen = index == selected
            val colors = tab.accent.colors
            val width by animateDpAsState(if (chosen) 60.dp else 40.dp, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tab width")
            val background by animateColorAsState(if (chosen) colors.container else colors.container.copy(alpha = 0f), tween(250), label = "tab")
            Column(
                Modifier
                    .width(each)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(chosen, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 6.dp),
                Arrangement.spacedBy(4.dp),
                Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(width = width, height = 34.dp).clip(CircleShape).background(background), Alignment.Center) {
                    Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(22.dp), tint = if (chosen) colors.ink else colors.strong)
                }
                Text(
                    stringResource(tab.label),
                    color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = style,
                    fontSize = size,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Shows [content] for the selected tab. It slides in from the side where the tab is. */
@Composable
fun TabContent(selected: Int, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    AnimatedContent(
        selected,
        modifier,
        transitionSpec = {
            val side = if (targetState > initialState) 1 else -1
            (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { side * it / 10 }) togetherWith
                (fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -side * it / 10 })
        },
        label = "tab content",
    ) { content(it) }
}

/** An icon on a pastel square, to recognise a section at a glance. */
@Composable
fun IconBadge(@DrawableRes icon: Int, accent: Accent, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val colors = accent.colors
    Box(modifier.size(size).clip(MaterialTheme.shapes.small).background(colors.container), Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(size * 0.55f), tint = colors.ink)
    }
}

/** A surface that gives way a little under the finger. */
fun Modifier.pressable(shape: Shape, onClick: () -> Unit): Modifier = composed {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).clickable(touches, LocalIndication.current, onClick = onClick)
}

/** Changes between light and dark. The icon shows the mode a tap leads to. */
@Composable
fun ThemeToggle(theme: ThemeSetting) {
    val dark = isDark
    IconButton({ theme.choose(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) }) {
        AnimatedContent(dark, transitionSpec = { (scaleIn(tween(250)) + fadeIn()) togetherWith (scaleOut(tween(150)) + fadeOut()) }, label = "theme") { isDark ->
            if (isDark) Icon(painterResource(R.drawable.ic_light_mode), stringResource(R.string.theme_to_light))
            else Icon(painterResource(R.drawable.ic_dark_mode), stringResource(R.string.theme_to_dark))
        }
    }
}

/**
 * A quiet road through pastel hills. A car drives in once when the picture appears. The picture means nothing, so screen
 * readers skip it. Android leaves the movement out for people who turned animations off.
 */
@Composable
fun RoadScene(modifier: Modifier = Modifier, carAt: Float = 0.72f, carWidth: Dp = 92.dp) {
    val dark = isDark
    val sky = Accent.SKY.colors
    val far = Accent.LAVENDER.colors
    val near = Accent.SAGE.colors
    val sun = Accent.BUTTER.colors
    val road = MaterialTheme.colorScheme.surfaceContainerHighest
    val line = MaterialTheme.colorScheme.surfaceContainerLowest
    val car = painterResource(R.drawable.ic_car)
    val carTint = ColorFilter.tint(Accent.PEACH.colors.let { if (dark) it.strong else it.ink })
    // Saved, so the car does not arrive again each time the owner comes back.
    var arrived by rememberSaveable { mutableStateOf(false) }
    val drive = remember { Animatable(if (arrived) 1f else 0f) }
    LaunchedEffect(Unit) {
        drive.animateTo(1f, tween(1600, delayMillis = 150, easing = FastOutSlowInEasing))
        arrived = true
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(sky.container, sky.container.copy(alpha = 0.35f))))
        // The sun, or the moon, rises a little while the car arrives.
        drawCircle(if (dark) sun.strong.copy(alpha = 0.8f) else sun.container, h * (if (dark) 0.12f else 0.17f), Offset(w * 0.86f, h * (0.36f - 0.08f * drive.value)))
        fun hills(top: Float, wave: Float, start: Float) = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * (top + start))
            cubicTo(w * 0.2f, h * (top - wave), w * 0.35f, h * (top - wave), w * 0.52f, h * top)
            cubicTo(w * 0.7f, h * (top + wave), w * 0.8f, h * (top - wave), w, h * (top - wave / 2))
            lineTo(w, h)
            close()
        }
        val shift = (1 - drive.value) * w * 0.04f
        translate(left = shift) { drawPath(hills(0.58f, 0.2f, 0f), far.container) }
        drawPath(hills(0.76f, 0.12f, -0.06f), near.container)
        val roadTop = h * 0.83f
        drawRect(road, Offset(0f, roadTop), Size(w, h - roadTop))
        val dash = 14.dp.toPx()
        drawLine(line, Offset(0f, h * 0.925f), Offset(w, h * 0.925f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), -drive.value * w))
        val carSize = Size(carWidth.toPx(), carWidth.toPx() / 2)
        val x = -carSize.width + (w * carAt - carSize.width / 2 + carSize.width) * drive.value
        translate(x, h * 0.9f - carSize.height * 0.93f) { with(car) { draw(carSize, colorFilter = carTint) } }
    }
}
