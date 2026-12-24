package com.krillsson.sysapi.core.metrics.cache

import com.krillsson.sysapi.config.CacheConfiguration
import com.krillsson.sysapi.core.domain.disk.Disk
import com.krillsson.sysapi.core.domain.disk.DiskLoad
import com.krillsson.sysapi.core.metrics.DiskMetrics
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class CachingDiskMetricsTest {

    private val diskMetrics = mockk<DiskMetrics>()
    private val cachingDiskMetrics = CachingDiskMetrics(diskMetrics, CacheConfiguration())

    @Test
    fun `answers null for a disk that does not exist`() {
        // Given
        every { diskMetrics.diskByName("sdz") } returns null
        every { diskMetrics.diskLoadByName("sdz") } returns null

        // When
        val disk = cachingDiskMetrics.diskByName("sdz")
        val diskLoad = cachingDiskMetrics.diskLoadByName("sdz")

        // Then
        disk shouldBe null
        diskLoad shouldBe null
    }

    @Test
    fun `answers a disk that exists from the cache`() {
        // Given
        val disk = mockk<Disk>()
        val diskLoad = mockk<DiskLoad>()
        every { diskMetrics.diskByName("sda") } returnsMany listOf(disk, null)
        every { diskMetrics.diskLoadByName("sda") } returnsMany listOf(diskLoad, null)

        // When
        cachingDiskMetrics.diskByName("sda")
        cachingDiskMetrics.diskLoadByName("sda")
        val cachedDisk = cachingDiskMetrics.diskByName("sda")
        val cachedDiskLoad = cachingDiskMetrics.diskLoadByName("sda")

        // Then
        cachedDisk shouldBe disk
        cachedDiskLoad shouldBe diskLoad
    }
}
