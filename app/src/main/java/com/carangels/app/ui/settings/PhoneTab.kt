package com.carangels.app.ui.settings

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.ai.Accelerator

@Composable
fun PhoneTab(viewModel: SettingsViewModel) {
    SettingsPage {
        Heading(R.string.engine_run_on)
        val choices = listOf(null) + Accelerator.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { index, accelerator ->
                SegmentedButton(
                    selected = viewModel.choice == accelerator,
                    onClick = { viewModel.choose(accelerator) },
                    shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                    label = { Text(accelerator?.name ?: stringResource(R.string.engine_auto)) },
                )
            }
        }
        Text(
            stringResource(R.string.engine_run_on_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        viewModel.skipped.forEach {
            Text(stringResource(R.string.engine_skipped, it.name), style = MaterialTheme.typography.bodyMedium)
        }

        Heading(R.string.engine_phone)
        val device = viewModel.device
        val context = LocalContext.current
        fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
        Fact(R.string.engine_chip, device.chip)
        Fact(R.string.engine_memory, stringResource(R.string.engine_memory_value, size(device.freeMemory), size(device.totalMemory)))
        Fact(R.string.engine_cpu, stringResource(R.string.engine_cpu_value, device.cpuCores, device.cpuThreads))
        Fact(R.string.engine_gpu, stringResource(if (device.hasGpu) R.string.engine_available else R.string.engine_gpu_unavailable))
        Fact(
            R.string.engine_npu,
            if (device.hasNpu) stringResource(R.string.engine_npu_available, device.chip)
            else stringResource(R.string.engine_npu_unavailable),
        )
        Fact(R.string.engine_storage, size(device.freeStorage))

        Heading(R.string.privacy_title)
        Text(stringResource(R.string.privacy_body))
    }
}

@Composable
private fun Fact(@StringRes label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(label), Modifier.weight(0.35f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.65f))
    }
}
