package com.krillsson.monitee.desktop.update

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class BrowserTest {

    @ParameterizedTest
    @CsvSource(
        "Windows 11, 'rundll32 url.dll,FileProtocolHandler'",
        "Mac OS X, open",
        "Linux, xdg-open"
    )
    fun `opens a page with the desktop's own handler`(osName: String, expected: String) {
        // When
        val command = Browser(osName).command("https://example.com")

        // Then
        command shouldBe expected.split(" ") + "https://example.com"
    }
}
