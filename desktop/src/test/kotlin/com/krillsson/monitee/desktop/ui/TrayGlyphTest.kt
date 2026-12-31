package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import com.krillsson.monitee.desktop.status.DisplayStatus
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
        "27.4, 4.6, clear",
        "22.6, 4.5, body",
    )
    fun `draws the chip in the ink colour with the pulse and the badge ring cut out`(x: Float, y: Float, expected: String) {
        // Given
        val bitmap = render(Color.White, TrayBadge(green, UPDATE_DOT, null), updateAvailable = false)

        // When
        val pixel = bitmap.getColor((x * SCALE).toInt(), (y * SCALE).toInt())

        // Then
        pixel shouldBe when (expected) {
            "body" -> Color.White.toArgb()
            "badge" -> green.toArgb()
            else -> 0
        }
    }

    @ParameterizedTest
    @CsvSource(
        "27.4, 4.6, dot",
        "29.5, 4.6, dot",
        "22.6, 4.5, clear",
        "10, 22, body",
        "25, 25, badge",
    )
    fun `marks an available update with a dot in the free corner`(x: Float, y: Float, expected: String) {
        // Given
        val bitmap = render(Color.White, TrayBadge(green, UPDATE_DOT, null), updateAvailable = true)

        // When
        val pixel = bitmap.getColor((x * SCALE).toInt(), (y * SCALE).toInt())

        // Then
        pixel shouldBe when (expected) {
            "dot" -> UPDATE_DOT.toArgb()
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

    @ParameterizedTest
    @CsvSource(
        "RUNNING, CHECK, 24.2, 27.2",
        "STARTING, DOTS, 28.2, 25",
        "STOPPING, DOTS, 21.8, 25",
        "FAILED, EXCLAMATION, 25, 28",
        "NOT_RESPONDING, EXCLAMATION, 25, 23",
        "STOPPED, SQUARE, 25, 25",
        "NOT_INSTALLED, SQUARE, 25, 25",
        "UNKNOWN, SQUARE, 25, 25",
    )
    fun `cuts the status mark out of an ink coloured dot when monochrome`(status: DisplayStatus, mark: TrayMark, x: Float, y: Float) {
        // Given
        val badge = status.trayBadge(Color.White, monochrome = true)
        val bitmap = render(Color.White, badge, updateAvailable = true)

        // When
        val pixels = listOf(x to y, 25f to 30.4f, 27.4f to 4.6f).map { (px, py) -> bitmap.getColor((px * SCALE).toInt(), (py * SCALE).toInt()) }

        // Then
        badge.mark shouldBe mark
        pixels shouldBe listOf(0, Color.White.toArgb(), Color.White.toArgb())
    }

    @Test
    fun `keeps the status colour without a mark when not monochrome`() {
        // When
        val badge = DisplayStatus.RUNNING.trayBadge(Color.White, monochrome = false)

        // Then
        badge shouldBe TrayBadge(green, UPDATE_DOT, null)
    }

    private fun render(ink: Color, badge: TrayBadge, updateAvailable: Boolean): Bitmap {
        val size = (32 * SCALE).toInt()
        val scene = ImageComposeScene(size, size, Density(1f)) {
            TrayGlyph(ink, badge, updateAvailable, Modifier.fillMaxSize())
        }
        val bitmap = Bitmap.makeFromImage(scene.render())
        scene.close()
        return bitmap
    }

    private companion object {
        const val SCALE = 4f
    }
}
