package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.isItemMissing
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.util.UUID

class SystemdServiceFailedMonitorTest {

    private val monitor = SystemdServiceFailedMonitor(
        UUID.randomUUID(),
        MonitorConfig("nginx.service", MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    private fun service(unit: String, active: String) = SystemCtl.ListServicesOutput.Item(
        active = active,
        description = unit,
        load = "loaded",
        sub = "dead",
        unit = unit
    )

    private fun input(services: List<SystemCtl.ListServicesOutput.Item>?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.systemdServices } returns services
        return input
    }

    @ParameterizedTest
    @CsvSource(
        "failed, CRITICAL",
        "active, NORMAL",
        "inactive, NORMAL",
        "activating, NORMAL"
    )
    fun `goes critical only once systemd reports the unit as failed`(active: String, expected: Monitor.Level) {
        // Given
        val given = input(listOf(service("nginx.service", active)))

        // When
        val value = monitor.selectValue(given)

        // Then
        monitor.levelFor(value!!) shouldBe expected
    }

    @Test
    fun `reads nothing for a unit systemd no longer lists`() {
        // Given
        val given = input(listOf(service("sshd.service", "failed")))

        // When
        val value = monitor.selectValue(given)

        // Then
        value.shouldBeNull()
    }

    @Test
    fun `is kept while systemd is unavailable`() {
        // When
        val missing = input(null).isItemMissing(monitor)

        // Then
        missing shouldBe false
    }
}
