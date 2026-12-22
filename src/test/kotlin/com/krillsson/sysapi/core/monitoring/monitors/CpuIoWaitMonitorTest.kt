package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.history.series.cpuLoad
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.util.UUID

class CpuIoWaitMonitorTest {

    private val monitor = CpuIoWaitMonitor(
        UUID.randomUUID(),
        MonitorConfig(
            null,
            MonitoredValue.FractionalValue(40f),
            Duration.ZERO,
            warningThreshold = MonitoredValue.FractionalValue(20f)
        )
    )

    @ParameterizedTest
    @CsvSource(
        "5.0, NORMAL",
        "25.0, WARNING",
        "45.0, CRITICAL"
    )
    fun `compares iowait to the thresholds`(ioWait: Double, expected: Monitor.Level) {
        // Given
        val input = mockk<MonitorInput>()
        every { input.load.cpuLoad } returns cpuLoad(ioWaitPercentage = ioWait)

        // When
        val value = monitor.selectValue(input)

        // Then
        monitor.levelFor(value) shouldBe expected
    }
}
