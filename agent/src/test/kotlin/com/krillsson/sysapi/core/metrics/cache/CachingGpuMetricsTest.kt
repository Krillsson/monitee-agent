package com.krillsson.sysapi.core.metrics.cache

import com.krillsson.sysapi.config.CacheConfiguration
import com.krillsson.sysapi.core.domain.gpu.GpuLoad
import com.krillsson.sysapi.core.metrics.GpuMetrics
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class CachingGpuMetricsTest {

    private val gpuMetrics = mockk<GpuMetrics>()
    private val cachingGpuMetrics = CachingGpuMetrics(gpuMetrics, CacheConfiguration())

    @Test
    fun `answers null for a gpu that does not exist`() {
        // Given
        every { gpuMetrics.gpuLoadById("missing") } returns null

        // When
        val gpuLoad = cachingGpuMetrics.gpuLoadById("missing")

        // Then
        gpuLoad shouldBe null
    }

    @Test
    fun `answers a gpu that exists from the cache`() {
        // Given
        val gpuLoad = mockk<GpuLoad>()
        every { gpuMetrics.gpuLoadById("gpu0") } returnsMany listOf(gpuLoad, null)

        // When
        cachingGpuMetrics.gpuLoadById("gpu0")
        val cachedGpuLoad = cachingGpuMetrics.gpuLoadById("gpu0")

        // Then
        cachedGpuLoad shouldBe gpuLoad
    }
}
