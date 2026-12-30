package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.history.series.connectivity
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration
import java.util.UUID

class ConnectivityMonitorTest {

    private val monitor = ConnectivityMonitor(
        id = UUID.randomUUID(),
        config = MonitorConfig(
            monitoredItemId = null,
            threshold = MonitoredValue.ConditionalValue(true),
            inertia = Duration.ofMinutes(1)
        )
    )

    private fun input(connected: Boolean?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.load.connectivity } returns connectivity(connected = connected)
        return input
    }

    @Test
    fun `selects no value before the first connectivity check has completed`() {
        // Given
        val input = input(connected = null)

        // When
        val value = monitor.selectValue(input)

        // Then
        value shouldBe null
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `selects the result of the last connectivity check`(connected: Boolean) {
        // Given
        val input = input(connected = connected)

        // When
        val value = monitor.selectValue(input)

        // Then
        value shouldBe MonitoredValue.ConditionalValue(connected)
    }

    @Test
    fun `is not evaluated before the first connectivity check has completed`() {
        // Given
        val input = input(connected = null)

        // When
        val evaluated = monitor.canEvaluate(input)

        // Then
        evaluated shouldBe false
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `is evaluated once a connectivity check has completed`(connected: Boolean) {
        // Given
        val input = input(connected = connected)

        // When
        val evaluated = monitor.canEvaluate(input)

        // Then
        evaluated shouldBe true
    }
}
