package com.carangels.app.ui

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.ai.EngineState
import kotlinx.coroutines.delay
import java.text.NumberFormat
import kotlin.math.exp

/**
 * How far a model has started. The runtime does not report it, so the bar follows the time the last start took. It
 * slows down but never stands still, and only reaches the end when the model is ready.
 */
fun loadProgress(elapsedMs: Long, expectedMs: Long): Float = 1f - exp(-2.2f * elapsedMs.coerceAtLeast(0) / expectedMs.coerceAtLeast(500))

@Composable
fun LoadingProgress(state: EngineState.Loading, modifier: Modifier = Modifier) {
    val elapsed by produceState(SystemClock.elapsedRealtime() - state.since, state) {
        while (true) {
            value = SystemClock.elapsedRealtime() - state.since
            delay(250)
        }
    }
    val progress by animateFloatAsState(loadProgress(elapsed, state.expectedMs), tween(250, easing = LinearEasing), label = "loading")
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(R.string.engine_loading, state.accelerator.name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.engine_loading_time, NumberFormat.getPercentInstance().format(progress.toDouble()), (elapsed / 1000).toInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.first) {
            Text(stringResource(R.string.engine_loading_first), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
