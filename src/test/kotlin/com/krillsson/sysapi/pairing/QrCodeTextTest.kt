package com.krillsson.sysapi.pairing

import io.kotest.matchers.shouldBe
import io.nayuki.qrcodegen.QrCode
import org.junit.jupiter.api.Test

class QrCodeTextTest {

    @Test
    fun `draws two module rows per line inside a quiet zone of four`() {
        // Given
        val dark = setOf(0 to 0, 1 to 1, 2 to 2)

        // When
        val text = QrCodeText.render(3) { x, y -> (x to y) in dark }

        // Then
        text shouldBe listOf(
            "███████████",
            "███████████",
            "████▄▀█████",
            "██████▄████",
            "███████████",
            "▀▀▀▀▀▀▀▀▀▀▀",
        ).joinToString("\n")
    }

    @Test
    fun `fits the largest allowed payload into version 9 at the lowest error correction`() {
        // Given
        val payload = "monitee://pair?" + "x".repeat(PairingPayload.MAX_BYTES - 15)

        // When
        val qrCode = QrCodeText.encode(payload)

        // Then
        qrCode.version shouldBe 9
        qrCode.errorCorrectionLevel shouldBe QrCode.Ecc.LOW
    }

    @Test
    fun `renders a version 9 code within 61 columns and 31 lines`() {
        // Given
        val qrCode = QrCodeText.encode("monitee://pair?" + "x".repeat(PairingPayload.MAX_BYTES - 15))

        // When
        val lines = QrCodeText.render(qrCode).lines()

        // Then
        lines.size shouldBe 31
        lines.maxOf { it.length } shouldBe 61
    }
}
