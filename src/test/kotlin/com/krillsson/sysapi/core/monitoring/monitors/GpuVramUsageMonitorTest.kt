package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.history.series.gpuLoad
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class GpuVramUsageMonitorTest {

    @Test
    fun `selects no value when the gpu does not report vram used`() {
        // Given
        val loads = listOf(gpuLoad(id = "gpu-0", vramUsedBytes = -1))

        // When
        val value = GpuVramUsageMonitor.value(loads, "gpu-0")

        // Then
        value shouldBe null
    }

    @Test
    fun `selects the vram used by the monitored gpu`() {
        // Given
        val loads = listOf(gpuLoad(id = "gpu-0", vramUsedBytes = 1024), gpuLoad(id = "gpu-1", vramUsedBytes = 2048))

        // When
        val value = GpuVramUsageMonitor.value(loads, "gpu-1")

        // Then
        value shouldBe MonitoredValue.NumericalValue(2048)
    }
}
