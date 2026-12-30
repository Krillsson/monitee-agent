package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.isItemMissing
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.softwareupdates.UpdateClassification
import com.krillsson.sysapi.softwareupdates.listedUpdates
import com.krillsson.sysapi.softwareupdates.softwareUpdate
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.UUID

class UpdatesAvailableMonitorTest {

    private val monitor = UpdatesAvailableMonitor(
        UUID.randomUUID(),
        MonitorConfig(null, MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    private fun input(updates: PendingUpdates.Listed?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.softwareUpdates } returns updates
        return input
    }

    @Test
    fun `goes critical on any pending update, whatever its classification`() {
        // Given
        val given = input(listedUpdates(softwareUpdate(classification = UpdateClassification.UNKNOWN)))

        // When
        val value = monitor.selectValue(given)

        // Then
        monitor.levelFor(value!!) shouldBe Monitor.Level.CRITICAL
    }

    @Test
    fun `stays normal with nothing pending`() {
        // Given
        val given = input(listedUpdates())

        // When
        val value = monitor.selectValue(given)

        // Then
        monitor.levelFor(value!!) shouldBe Monitor.Level.NORMAL
    }

    @Test
    fun `is kept where updates can't be listed`() {
        // When
        val missing = input(null).isItemMissing(monitor)

        // Then
        missing shouldBe false
    }
}
