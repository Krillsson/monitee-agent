package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.isItemMissing
import com.krillsson.sysapi.windows.services.WindowsService
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.util.UUID

class WindowsServiceRunningMonitorTest {

    private val monitor = WindowsServiceRunningMonitor(
        UUID.randomUUID(),
        MonitorConfig("Spooler", MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    private fun input(services: List<WindowsService>?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.windowsServices } returns services
        return input
    }

    @ParameterizedTest
    @CsvSource(
        "RUNNING, NORMAL",
        "STOPPED, CRITICAL",
        "PAUSED, CRITICAL",
        "STOP_PENDING, CRITICAL"
    )
    fun `goes critical while the service is not running`(state: WindowsService.State, expected: Monitor.Level) {
        // Given
        val given = input(listOf(WindowsService("Spooler", "Print Spooler", WindowsService.Type.WIN32_OWN_PROCESS, state, 0)))

        // When
        val value = monitor.selectValue(given)

        // Then
        monitor.levelFor(value!!) shouldBe expected
    }

    @Test
    fun `is kept off windows`() {
        // When
        val missing = input(null).isItemMissing(monitor)

        // Then
        missing shouldBe false
    }
}
