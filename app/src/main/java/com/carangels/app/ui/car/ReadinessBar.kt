package com.carangels.app.ui.car

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.CarDocument
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.ReadState
import com.carangels.app.ui.car.service.StateColors
import com.carangels.app.ui.theme.Accent

/** What the assistant can do with a document now. */
enum class Readiness(@StringRes val text: Int, @DrawableRes val icon: Int) {
    READY(R.string.documents_state_ready, R.drawable.ic_check),
    READING(R.string.documents_state_reading, R.drawable.ic_hourglass_empty),

    /** A photo or video that no model has looked at. Its name and the words in it are known. */
    WORDS(R.string.documents_state_words, R.drawable.ic_visibility),
    FAILED(R.string.documents_state_failed, R.drawable.ic_warning),
}

val CarDocument.readiness: Readiness
    get() = when (readState) {
        ReadState.WAITING -> Readiness.READING
        ReadState.FAILED -> Readiness.FAILED
        ReadState.READY -> if (kind == DocumentKind.PDF || studied) Readiness.READY else Readiness.WORDS
    }

private val Readiness.color: Color
    @Composable get() = when (this) {
        Readiness.READY -> StateColors.good
        Readiness.READING -> Accent.SKY.colors.strong
        Readiness.WORDS -> StateColors.warning
        Readiness.FAILED -> StateColors.critical
    }

/**
 * Shows how many documents of the car the assistant can use.
 *
 * @param only the kind the list below is limited to, or null for all
 * @param below what the model in use has made of them
 */
@Composable
fun ReadinessBar(documents: List<CarDocument>, only: Readiness?, onOnly: (Readiness?) -> Unit, below: @Composable () -> Unit) {
    val counts = Readiness.entries.associateWith { kind -> documents.count { it.readiness == kind } }.filterValues { it > 0 }
    val ready = counts[Readiness.READY] ?: 0
    val complete = ready == documents.size
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 14.dp, vertical = 12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (complete) Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(22.dp), tint = StateColors.good)
            Text(
                if (complete) stringResource(R.string.documents_state_all) else stringResource(R.string.documents_state, ready, documents.size),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        // The numbers are in the text above and in the buttons below.
        // What is still being read is pale, so a bar without a ready document does not look full.
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
            counts.forEach { (kind, count) ->
                val share by animateFloatAsState(count.toFloat(), label = "share")
                Box(Modifier.weight(share.coerceAtLeast(0.01f)).fillMaxHeight().background(if (kind == Readiness.READING) kind.color.copy(alpha = 0.25f) else kind.color))
            }
        }
        if (!complete) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                counts.forEach { (kind, count) ->
                    FilterChip(
                        only == kind, { onOnly(if (only == kind) null else kind) }, { Text(stringResource(kind.text, count)) },
                        leadingIcon = { Icon(painterResource(kind.icon), contentDescription = null, Modifier.size(16.dp), tint = kind.color) },
                    )
                }
            }
        }
        if (Readiness.WORDS in counts) Text(stringResource(R.string.documents_state_words_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        below()
    }
}
