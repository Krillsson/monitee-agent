package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.Bitmap
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TrayGlyphTest {

    private val green = Color(0xFF2E7D32)

    @ParameterizedTest
    @CsvSource(
        "10, 22, body",
        "3, 15.5, body",
        "12.4, 15.6, clear",
        "17.8, 19, clear",
        "20, 20, clear",
        "25, 25, badge",
        "28, 28, badge",
        "31, 2, clear",
    )
    fun `draws the chip in the ink colour with the pulse and the badge ring cut out`(x: Float, y: Float, expected: String) {
        // Given
        val bitmap = render(Color.White, green)

        // When
        val pixel = bitmap.getColor((x * SCALE).toInt(), (y * SCALE).toInt())

        // Then
        pixel shouldBe when (expected) {
            "body" -> Color.White.toArgb()
            "badge" -> green.toArgb()
            else -> 0
        }
    }

    @Test
    fun `uses white ink on a dark menu bar and black on a light one`() {
        // When
        val inks = listOf(trayInk(darkMenuBar = true), trayInk(darkMenuBar = false))

        // Then
        inks shouldBe listOf(Color.White, Color.Black)
    }

    private fun render(ink: Color, badge: Color): Bitmap {
        val size = (32 * SCALE).toInt()
        val scene = ImageComposeScene(size, size, Density(1f)) {
            TrayGlyph(ink, badge, Modifier.fillMaxSize())
        }
        val bitmap = Bitmap.makeFromImage(scene.render())
        scene.close()
        return bitmap
    }

    private companion object {
        const val SCALE = 4f
    }
}
