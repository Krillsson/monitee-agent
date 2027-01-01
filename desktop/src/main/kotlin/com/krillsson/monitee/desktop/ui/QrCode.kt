package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.nayuki.qrcodegen.QrCode

@Composable
fun QrCode(text: String, size: Dp = 240.dp) {
    val qrCode = remember(text) { QrCode.encodeText(text, QrCode.Ecc.LOW) }
    Canvas(Modifier.size(size)) {
        val modules = qrCode.size + QUIET_ZONE * 2
        val moduleSize = this.size.minDimension / modules
        drawRect(Color.White)
        for (y in 0 until qrCode.size) {
            for (x in 0 until qrCode.size) {
                if (qrCode.getModule(x, y)) {
                    drawRect(
                        Color.Black,
                        topLeft = Offset((x + QUIET_ZONE) * moduleSize, (y + QUIET_ZONE) * moduleSize),
                        size = Size(moduleSize, moduleSize)
                    )
                }
            }
        }
    }
}

private const val QUIET_ZONE = 4
