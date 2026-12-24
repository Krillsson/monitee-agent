package com.krillsson.sysapi.pairing

import io.nayuki.qrcodegen.QrCode
import io.nayuki.qrcodegen.QrSegment

object QrCodeText {

    private const val QUIET_ZONE = 4

    fun encode(text: String): QrCode = QrCode.encodeSegments(
        QrSegment.makeSegments(text),
        QrCode.Ecc.LOW,
        QrCode.MIN_VERSION,
        QrCode.MAX_VERSION,
        -1,
        false
    )

    fun render(qrCode: QrCode): String = render(qrCode.size) { x, y -> qrCode.getModule(x, y) }

    fun render(size: Int, isDark: (Int, Int) -> Boolean): String {
        val span = -QUIET_ZONE until size + QUIET_ZONE
        // Light modules are the filled ones, so the code reads the right way round on a dark terminal.
        val isLight = { x: Int, y: Int -> x !in 0 until size || y !in 0 until size || !isDark(x, y) }
        return (span step 2).joinToString("\n") { y ->
            span.joinToString("") { x -> block(isLight(x, y), y + 1 in span && isLight(x, y + 1)) }
        }
    }

    private fun block(top: Boolean, bottom: Boolean): String = when {
        top && bottom -> "█"
        top -> "▀"
        bottom -> "▄"
        else -> " "
    }
}
