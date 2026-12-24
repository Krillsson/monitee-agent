package com.krillsson.sysapi.core.metrics.cache

import com.krillsson.sysapi.config.CacheConfiguration
import com.krillsson.sysapi.core.domain.filesystem.FileSystem
import com.krillsson.sysapi.core.domain.filesystem.FileSystemLoad
import com.krillsson.sysapi.core.metrics.FileSystemMetrics
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class CachingFileSystemMetricsTest {

    private val fileSystemMetrics = mockk<FileSystemMetrics>()
    private val cachingFileSystemMetrics = CachingFileSystemMetrics(fileSystemMetrics, CacheConfiguration())

    @Test
    fun `answers null for a filesystem that does not exist`() {
        // Given
        every { fileSystemMetrics.fileSystemById("missing") } returns null
        every { fileSystemMetrics.fileSystemLoadById("missing") } returns null

        // When
        val fileSystem = cachingFileSystemMetrics.fileSystemById("missing")
        val fileSystemLoad = cachingFileSystemMetrics.fileSystemLoadById("missing")

        // Then
        fileSystem shouldBe null
        fileSystemLoad shouldBe null
    }

    @Test
    fun `answers a filesystem that exists from the cache`() {
        // Given
        val fileSystem = mockk<FileSystem>()
        val fileSystemLoad = mockk<FileSystemLoad>()
        every { fileSystemMetrics.fileSystemById("root") } returnsMany listOf(fileSystem, null)
        every { fileSystemMetrics.fileSystemLoadById("root") } returnsMany listOf(fileSystemLoad, null)

        // When
        cachingFileSystemMetrics.fileSystemById("root")
        cachingFileSystemMetrics.fileSystemLoadById("root")
        val cachedFileSystem = cachingFileSystemMetrics.fileSystemById("root")
        val cachedFileSystemLoad = cachingFileSystemMetrics.fileSystemLoadById("root")

        // Then
        cachedFileSystem shouldBe fileSystem
        cachedFileSystemLoad shouldBe fileSystemLoad
    }
}
