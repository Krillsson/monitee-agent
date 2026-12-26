package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer

private const val GRID = 32f
private val PIN_OFFSETS = listOf(9.4f, 14.8f, 20.2f)
private val BADGE_CENTER = Offset(25f, 25f)
private val UPDATE_CENTER = Offset(27.4f, 4.6f)
val UPDATE_DOT = Color(0xFF1E88E5)

fun trayInk(darkMenuBar: Boolean): Color = if (darkMenuBar) Color.White else Color.Black

@Composable
fun TrayGlyph(ink: Color, badge: Color, updateAvailable: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val unit = size.minDimension / GRID
        drawRoundRect(ink, Offset(7.2f, 7.2f) * unit, Size(17.6f, 17.6f) * unit, CornerRadius(3f * unit))
        drawPins(ink, unit)
        drawPath(pulse(unit), Color.Black, style = Stroke(2.3f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
        drawCircle(Color.Black, 8.2f * unit, BADGE_CENTER * unit, blendMode = BlendMode.Clear)
        drawCircle(badge, 6f * unit, BADGE_CENTER * unit)
        if (updateAvailable) {
            drawCircle(Color.Black, 5f * unit, UPDATE_CENTER * unit, blendMode = BlendMode.Clear)
            drawCircle(UPDATE_DOT, 3.6f * unit, UPDATE_CENTER * unit)
        }
    }
}

private fun DrawScope.drawPins(ink: Color, unit: Float) {
    val across = Size(2.6f, 4f) * unit
    val down = Size(4f, 2.6f) * unit
    val radius = CornerRadius(1.1f * unit)
    PIN_OFFSETS.forEach { offset ->
        drawRoundRect(ink, Offset(offset, 1.6f) * unit, across, radius)
        drawRoundRect(ink, Offset(1.6f, offset) * unit, down, radius)
    }
    PIN_OFFSETS.dropLast(1).forEach { offset ->
        drawRoundRect(ink, Offset(offset, 26.4f) * unit, across, radius)
        drawRoundRect(ink, Offset(26.4f, offset) * unit, down, radius)
    }
}

private fun pulse(unit: Float) = Path().apply {
    moveTo(9.6f * unit, 15.6f * unit)
    relativeLineTo(2.8f * unit, 0f)
    relativeLineTo(2.4f * unit, -5f * unit)
    relativeLineTo(3f * unit, 8.6f * unit)
    relativeLineTo(2f * unit, -3.6f * unit)
    relativeLineTo(1.6f * unit, 0f)
}
