package com.krillsson.monitee.desktop

import com.krillsson.monitee.desktop.service.CommandResult
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TrayAvailabilityTest {

    @ParameterizedTest
    @CsvSource(
        "0, 'b true\n', true",
        "0, 'b false\n', false",
        "1, 'Failed to get property IsStatusNotifierHostRegistered on interface org.kde.StatusNotifierWatcher: The name is not activatable', false",
        "-2, 'Cannot run program \"busctl\"', false"
    )
    fun `trusts the tray on Linux only when a status notifier host is registered`(exitCode: Int, output: String, expected: Boolean) {
        // When
        val available = TrayAvailability.hostRegistered(CommandResult(exitCode, output))

        // Then
        available shouldBe expected
    }

    @Test
    fun `assumes a tray outside Linux`() {
        // When
        val available = TrayAvailability.check({ error("not asked") }, "Windows 11")

        // Then
        available shouldBe true
    }
}
