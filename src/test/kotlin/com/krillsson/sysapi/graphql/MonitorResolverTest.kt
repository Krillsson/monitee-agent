package com.krillsson.sysapi.graphql

import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInputCreator
import com.krillsson.sysapi.core.monitoring.MonitorManager
import com.krillsson.sysapi.core.monitoring.MonitorMaxValueInput
import com.krillsson.sysapi.core.monitoring.monitors.UpsLoadWattMonitor
import com.krillsson.sysapi.core.monitoring.toNumericalValue
import com.krillsson.sysapi.graphql.domain.NumericalValue
import com.krillsson.sysapi.graphql.domain.asMonitor
import com.krillsson.sysapi.ups.UpsDevice
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.UUID

class MonitorResolverTest {

    private val monitor = UpsLoadWattMonitor(
        UUID.randomUUID(),
        MonitorConfig("ups", 500L.toNumericalValue(), Duration.ZERO)
    )

    private fun resolver(upsDevices: List<UpsDevice>): MonitorResolver {
        val input = mockk<MonitorMaxValueInput>()
        every { input.upsDevices } returns upsDevices
        val creator = mockk<MonitorInputCreator>()
        every { creator.createMaxValueInput() } returns input
        val manager = mockk<MonitorManager>()
        every { manager.getById(monitor.id) } returns monitor
        return MonitorResolver(mockk(), manager, mockk(), mockk(), mockk(), creator)
    }

    @Test
    fun `reports the max value of the monitored item`() {
        // Given
        val device = mockk<UpsDevice>()
        every { device.id } returns "ups"
        every { device.realPowerNominalWatts } returns 600

        // When
        val maxValue = resolver(listOf(device)).maxValue(monitor.asMonitor())

        // Then
        maxValue shouldBe NumericalValue(600)
    }

    @Test
    fun `falls back to the threshold while the max value is unknown`() {
        // When
        val maxValue = resolver(emptyList()).maxValue(monitor.asMonitor())

        // Then
        maxValue shouldBe NumericalValue(500)
    }
}
