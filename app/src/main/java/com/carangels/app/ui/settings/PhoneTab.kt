package com.carangels.app.ui.settings

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.Accelerator
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.InferencePlanner
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.LoadingProgress
import com.carangels.app.ui.theme.Accent
import kotlin.math.roundToInt

@Composable
fun PhoneTab(viewModel: SettingsViewModel) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val device = viewModel.device
    SettingsPage {
        Heading(R.string.engine_auto_title)
        Text(stringResource(R.string.engine_auto_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(Accent.SKY.colors.container, Accent.SKY.colors.ink)) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                IconBadge(R.drawable.ic_memory, Accent.SKY)
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { Decision(viewModel, engine) }
            }
        }
        if (viewModel.skipped.isNotEmpty()) {
            Text(stringResource(R.string.engine_skipped, viewModel.skipped.joinToString { it.name }), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(viewModel::forgetCrashes) { Text(stringResource(R.string.engine_retry)) }
        }

        Heading(R.string.engine_phone)
        val context = LocalContext.current
        fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
        Fact(R.string.engine_chip, device.chip)
        Fact(R.string.engine_memory, stringResource(R.string.engine_memory_value, size(device.freeMemory), size(device.totalMemory)))
        Fact(R.string.engine_largest, size(InferencePlanner.largestModel(device)))
        Fact(R.string.engine_cpu, stringResource(R.string.engine_cpu_value, device.cpuCores, device.cpuThreads))
        Fact(R.string.engine_gpu, stringResource(if (device.hasGpu) R.string.engine_available else R.string.engine_gpu_unavailable))
        Fact(
            R.string.engine_npu,
            if (device.hasNpu) stringResource(R.string.engine_npu_available, device.chip)
            else stringResource(R.string.engine_npu_unavailable),
        )
        Fact(R.string.engine_storage, size(device.freeStorage))
        Fact(
            R.string.engine_condition,
            stringResource(if (device.hot) R.string.engine_hot else if (device.savingPower) R.string.engine_saving else R.string.engine_normal),
        )

        Heading(R.string.privacy_title)
        Text(stringResource(R.string.privacy_body))
    }
}

/** What the app chose for the loaded model, and why. */
@Composable
private fun Decision(viewModel: SettingsViewModel, engine: EngineState) {
    when (engine) {
        is EngineState.Ready -> {
            Text("${ModelCatalog.byFile(engine.model)?.name ?: engine.model} · ${engine.accelerator.name}", style = MaterialTheme.typography.titleMedium)
            val speeds = viewModel.speeds(engine.model)
            Text(
                stringResource(
                    when {
                        engine.accelerator == Accelerator.NPU -> R.string.engine_why_npu
                        engine.accelerator == Accelerator.GPU -> R.string.engine_why_gpu
                        !viewModel.device.hasGpu -> R.string.engine_why_cpu_only
                        Accelerator.GPU in viewModel.skipped -> R.string.engine_why_cpu_safe
                        else -> R.string.engine_why_cpu_faster
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            speeds[engine.accelerator]?.let {
                Text(stringResource(R.string.engine_speed, it.usualAnswer.roundToInt().coerceAtLeast(1)), style = MaterialTheme.typography.bodyMedium)
            }
            if (engine.senses) Text(stringResource(R.string.engine_senses), style = MaterialTheme.typography.bodyMedium)
        }
        is EngineState.Loading -> LoadingProgress(engine)
        else -> Text(stringResource(R.string.engine_none), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Fact(@StringRes label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(label), Modifier.weight(0.35f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.65f))
    }
}
