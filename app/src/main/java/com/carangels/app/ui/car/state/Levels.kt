package com.carangels.app.ui.car.state

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.carangels.app.R
import com.carangels.app.data.CarArea
import com.carangels.app.data.PointLevel
import com.carangels.app.data.WorkKind
import com.carangels.app.ui.car.service.StateColors
import com.carangels.app.ui.theme.Accent

/** Always beside an icon or a word, because not everyone can tell these colours apart. */
val PointLevel.color: Color
    @Composable get() = when (this) {
        PointLevel.UNKNOWN -> MaterialTheme.colorScheme.outline
        PointLevel.GOOD -> StateColors.good
        PointLevel.WATCH -> StateColors.warning
        PointLevel.ACT -> StateColors.serious
        PointLevel.URGENT -> StateColors.critical
    }

/** Each one has another outline, so they can be told apart in black and white. */
@get:DrawableRes
val PointLevel.icon: Int
    get() = when (this) {
        PointLevel.UNKNOWN -> R.drawable.ic_help
        PointLevel.GOOD -> R.drawable.ic_check_circle
        PointLevel.WATCH -> R.drawable.ic_visibility
        PointLevel.ACT -> R.drawable.ic_build
        PointLevel.URGENT -> R.drawable.ic_warning
    }

@get:DrawableRes
val CarArea.icon: Int
    get() = when (this) {
        CarArea.ENGINE -> R.drawable.ic_engine
        CarArea.FLUIDS -> R.drawable.ic_water_drop
        CarArea.GEARBOX -> R.drawable.ic_auto_transmission
        CarArea.BRAKES -> R.drawable.ic_album
        CarArea.CHASSIS -> R.drawable.ic_damper
        CarArea.TYRES -> R.drawable.ic_tire_repair
        CarArea.ELECTRICS -> R.drawable.ic_electric_bolt
        CarArea.BODYWORK -> R.drawable.ic_format_paint
        CarArea.EXTERIOR -> R.drawable.ic_highlight
        CarArea.INTERIOR -> R.drawable.ic_airline_seat_recline_normal
        CarArea.GENERAL -> R.drawable.ic_directions_car
    }

val CarArea.accent: Accent
    get() = when (this) {
        CarArea.ENGINE, CarArea.GEARBOX -> Accent.PEACH
        CarArea.FLUIDS, CarArea.EXTERIOR -> Accent.SKY
        CarArea.BRAKES -> Accent.ROSE
        CarArea.CHASSIS, CarArea.TYRES -> Accent.LAVENDER
        CarArea.ELECTRICS, CarArea.INTERIOR -> Accent.BUTTER
        CarArea.BODYWORK, CarArea.GENERAL -> Accent.SAGE
    }

@get:DrawableRes
val WorkKind.icon: Int
    get() = when (this) {
        WorkKind.REPLACED -> R.drawable.ic_swap_horiz
        WorkKind.REPAIRED -> R.drawable.ic_build
        WorkKind.SERVICED -> R.drawable.ic_oil_barrel
        WorkKind.CHECKED -> R.drawable.ic_visibility
        WorkKind.ADVISED -> R.drawable.ic_error
    }

@Composable
fun LevelLabel(level: PointLevel, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Icon(painterResource(level.icon), contentDescription = null, Modifier.size(size), tint = level.color)
        Text(stringResource(level.label), style = MaterialTheme.typography.labelLarge)
    }
}
