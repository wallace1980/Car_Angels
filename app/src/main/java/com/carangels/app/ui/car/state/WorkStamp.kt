package com.carangels.app.ui.car.state

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.CarArea
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.WorkKind
import com.carangels.app.ui.garage.StampShape
import com.carangels.app.ui.pressable
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Currency

/** "1,250.50 €" as the phone's country writes it. */
fun price(cents: Long, currency: String): String {
    val amount = BigDecimal.valueOf(cents, 2)
    return try {
        NumberFormat.getCurrencyInstance().apply { this.currency = Currency.getInstance(currency) }.format(amount)
    } catch (_: IllegalArgumentException) { // No currency on the bill.
        NumberFormat.getNumberInstance().apply { minimumFractionDigits = 2 }.format(amount)
    }
}

/** One visit to a garage as a postage stamp, with the day in its postmark. */
@Composable
fun WorkStamp(entry: OutServiceWithItems, unit: DistanceUnit, onClick: (() -> Unit)? = null) {
    val service = entry.service
    val areas = entry.items.filter { it.kind != WorkKind.ADVISED }.ifEmpty { entry.items }.map { it.area }.distinct()
    val accent = (areas.firstOrNull() ?: CarArea.GENERAL).accent.colors
    val shape = remember { StampShape() }
    val frame = Modifier.fillMaxWidth().let { if (onClick != null) it.pressable(shape, onClick) else it.clip(shape) }.background(accent.container).padding(16.dp)
    Row(frame.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(service.title, color = accent.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val place = listOfNotNull(service.garage.takeIf { it.isNotBlank() }, service.odometerKm?.let { unit.format(it) }, service.totalCents?.let { price(it, service.currency) }).joinToString(" · ")
            if (place.isNotEmpty()) Text(place, color = accent.ink, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { areas.take(6).forEach { Icon(painterResource(it.icon), stringResource(it.label), Modifier.size(20.dp), tint = accent.ink) } }
            val open = entry.items.count { it.kind == WorkKind.ADVISED && !it.settled }
            if (open > 0) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_error), contentDescription = null, Modifier.size(18.dp), tint = accent.ink)
                Text(pluralStringResource(R.plurals.out_advice, open, open), color = accent.ink, style = MaterialTheme.typography.labelLarge)
            }
        }
        Postmark(service.doneOn, accent.ink)
    }
}

@Composable
private fun Postmark(day: LocalDate, ink: androidx.compose.ui.graphics.Color) {
    val month = remember(day) { day.format(DateTimeFormatter.ofPattern("LLL")).trimEnd('.') }
    Box(Modifier.size(84.dp).rotate(-12f), Alignment.Center) {
        val faded = ink.copy(alpha = 0.7f)
        Canvas(Modifier.size(84.dp)) {
            val width = 1.5.dp.toPx()
            drawCircle(faded, size.minDimension / 2 - width, style = Stroke(width))
            drawCircle(faded, size.minDimension / 2 - 4.5.dp.toPx(), style = Stroke(width / 2))
            // The wavy lines that cancel a stamp.
            for (line in 0..2) {
                val wave = Path()
                val top = size.height * 0.2f + line * 3.5.dp.toPx()
                for (step in 0..12) {
                    val x = size.width * (0.24f + 0.52f * step / 12)
                    val y = top + if (step % 2 == 0) 0f else 2.dp.toPx()
                    if (step == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
                }
                drawPath(wave, faded.copy(alpha = 0.45f), style = Stroke(width / 2))
            }
            drawLine(faded, Offset(size.width * 0.2f, size.height * 0.79f), Offset(size.width * 0.8f, size.height * 0.79f), width / 2)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${day.dayOfMonth} $month", Modifier.padding(top = 12.dp), color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
            Text(day.year.toString(), color = ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}
