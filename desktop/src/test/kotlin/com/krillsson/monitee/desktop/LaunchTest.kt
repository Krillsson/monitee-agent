package com.krillsson.monitee.desktop

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.nio.file.Path

class LaunchTest {

    @ParameterizedTest
    @CsvSource(
        "Linux, '', true, true",
        "Linux, --in-tray, true, false",
        "Linux, --in-tray, false, true",
        "Windows 11, '', true, true",
        "Windows 11, --in-tray, true, false",
        "Mac OS X, '', true, false"
    )
    fun `opens the window unless started for the tray`(osName: String, argument: String, trayAvailable: Boolean, expected: Boolean) {
        // Given
        val args = listOf(argument).filter { it.isNotEmpty() }

        // When
        val opens = Launch.opensWindow(args, osName, trayAvailable)

        // Then
        opens shouldBe expected
    }

    @ParameterizedTest
    @CsvSource(
        "/run/user/1000, /run/user/1000",
        "'', /tmp",
        ", /tmp"
    )
    fun `keeps the lock in the user's runtime directory when there is one`(runtimeDirectory: String?, expected: String) {
        // When
        val directory = Launch.lockDirectory(runtimeDirectory, "/tmp")

        // Then
        directory shouldBe Path.of(expected)
    }
}
