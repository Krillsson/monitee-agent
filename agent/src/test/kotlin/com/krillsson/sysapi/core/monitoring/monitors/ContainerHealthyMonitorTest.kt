package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.domain.docker.Health
import com.krillsson.sysapi.core.domain.docker.State
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.docker.container
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.util.UUID

class ContainerHealthyMonitorTest {

    private val monitor = ContainerHealthyMonitor(
        UUID.randomUUID(),
        MonitorConfig("a1", MonitoredValue.ConditionalValue(true), Duration.ZERO)
    )

    @ParameterizedTest
    @CsvSource(
        "RUNNING, unhealthy, CRITICAL",
        "RUNNING, healthy, NORMAL",
        "RUNNING, starting, NORMAL",
        "RUNNING, , NORMAL",
        "EXITED, unhealthy, NORMAL"
    )
    fun `goes critical only while a running container is unhealthy`(state: State, status: String?, expected: Monitor.Level) {
        // Given
        val health = status?.let { Health(it, 3, emptyList()) }
        val input = mockk<MonitorInput>()
        every { input.containers } returns listOf(container("a1", "web").copy(state = state, health = health))

        // When
        val value = monitor.selectValue(input)

        // Then
        monitor.levelFor(value!!) shouldBe expected
    }
}
