package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.isItemMissing
import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdate
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.UUID

class OperatingSystemUpdateAvailableMonitorTest {

    private val monitor = OperatingSystemUpdateAvailableMonitor(
        UUID.randomUUID(),
        MonitorConfig(null, MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    private fun input(update: OperatingSystemUpdate?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.operatingSystemUpdate } returns update
        return input
    }

    @ParameterizedTest
    @CsvSource(
        "true, CRITICAL",
        "false, NORMAL"
    )
    fun `goes critical while a newer release is out`(isUpdateAvailable: Boolean, expected: Monitor.Level) {
        // Given
        val given = input(OperatingSystemUpdate("7.1.4", "7.4.1", isUpdateAvailable, null, START_OF_TIME))

        // When
        val value = monitor.selectValue(given)

        // Then
        monitor.levelFor(value!!) shouldBe expected
    }

    @Test
    fun `is kept before the release has been checked`() {
        // When
        val missing = input(null).isItemMissing(monitor)

        // Then
        missing shouldBe false
    }
}
