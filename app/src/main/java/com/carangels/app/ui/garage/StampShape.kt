package com.carangels.app.ui.garage

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A postage stamp outline: a rectangle with half-round perforations along every edge. */
class StampShape(private val hole: Dp = 3.5.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val radius = with(density) { hole.toPx() }
        val holes = Path()
        fun punch(x: Float, y: Float) = holes.addOval(Rect(Offset(x, y), radius))

        // The spacing is stretched slightly so a whole number of holes fits and every corner matches.
        val columns = (size.width / (radius * 3.2f)).roundToInt().coerceAtLeast(1)
        val rows = (size.height / (radius * 3.2f)).roundToInt().coerceAtLeast(1)
        for (i in 0..columns) {
            val x = size.width * i / columns
            punch(x, 0f)
            punch(x, size.height)
        }
        for (i in 1 until rows) {
            val y = size.height * i / rows
            punch(0f, y)
            punch(size.width, y)
        }
        val paper = Path().apply { addRect(Rect(Offset.Zero, size)) }
        return Outline.Generic(Path.combine(PathOperation.Difference, paper, holes))
    }
}
