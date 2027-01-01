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

class SecurityUpdatesAvailableMonitorTest {

    private val monitor = SecurityUpdatesAvailableMonitor(
        UUID.randomUUID(),
        MonitorConfig(null, MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    private fun input(updates: PendingUpdates.Listed?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.softwareUpdates } returns updates
        return input
    }

    @Test
    fun `goes critical as soon as one security update is pending`() {
        // Given
        val given = input(listedUpdates(softwareUpdate("curl", classification = UpdateClassification.OTHER), softwareUpdate("openssl")))

        // When
        val value = monitor.selectValue(given)

        // Then
        value shouldBe MonitoredValue.ConditionalValue(false)
        monitor.levelFor(value!!) shouldBe Monitor.Level.CRITICAL
    }

    @Test
    fun `stays normal while only other updates are pending`() {
        // Given
        val given = input(
            listedUpdates(
                softwareUpdate("curl", classification = UpdateClassification.OTHER),
                softwareUpdate("tzdata", classification = UpdateClassification.UNKNOWN)
            )
        )

        // When
        val value = monitor.selectValue(given)

        // Then
        value shouldBe MonitoredValue.ConditionalValue(true)
        monitor.levelFor(value!!) shouldBe Monitor.Level.NORMAL
    }

    @Test
    fun `is kept where updates can't be listed`() {
        // Given
        val given = input(null)

        // When
        val missing = given.isItemMissing(monitor)

        // Then
        missing shouldBe false
    }
}
