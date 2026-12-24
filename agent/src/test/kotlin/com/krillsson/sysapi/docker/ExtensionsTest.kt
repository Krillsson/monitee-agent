package com.krillsson.sysapi.docker

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.github.dockerjava.api.model.MemoryStatsConfig
import com.krillsson.sysapi.core.domain.docker.Config
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import com.github.dockerjava.api.model.Container as DockerJavaContainer

class ExtensionsTest {

    private val mapper = ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private fun memoryStats(json: String): MemoryStatsConfig = mapper.readValue(json, MemoryStatsConfig::class.java)

    private val emptyConfig = Config(emptyList(), emptyList(), emptyList(), emptyList())

    private fun listedContainer(image: String, imageId: String): DockerJavaContainer = mapper.readValue(
        """{"Id": "abc", "Names": ["/app"], "Image": "$image", "ImageID": "$imageId", "Ports": [], "Mounts": [], "State": "running"}""",
        DockerJavaContainer::class.java
    )

    @Test
    fun `subtracts inactive_file from the usage on cgroup v2`() {
        // Given
        val stats = memoryStats(
            """{"usage": 600, "limit": 1000, "stats": {"anon": 350, "file": 250, "inactive_file": 200, "active_file": 50}}"""
        )

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 400
        memoryUsage.limitBytes shouldBe 1000
        memoryUsage.usagePercent shouldBe (40.0 plusOrMinus 0.0001)
    }

    @Test
    fun `subtracts total_inactive_file rather than inactive_file or cache on cgroup v1`() {
        // Given
        val stats = memoryStats(
            """{"usage": 800, "limit": 2000, "stats": {"cache": 500, "inactive_file": 100, "total_inactive_file": 300, "total_cache": 500}}"""
        )

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 500
        memoryUsage.usagePercent shouldBe (25.0 plusOrMinus 0.0001)
    }

    @Test
    fun `falls back to inactive_file on cgroup v1 when total_inactive_file is not smaller than the usage`() {
        // Given
        val stats = memoryStats(
            """{"usage": 800, "limit": 2000, "stats": {"inactive_file": 100, "total_inactive_file": 900}}"""
        )

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 700
    }

    @Test
    fun `keeps the whole usage when inactive_file is larger than the usage`() {
        // Given
        val stats = memoryStats("""{"usage": 600, "limit": 1000, "stats": {"inactive_file": 900}}""")

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 600
        memoryUsage.usagePercent shouldBe (60.0 plusOrMinus 0.0001)
    }

    @Test
    fun `keeps the whole usage when docker reports no inactive file pages`() {
        // Given
        val stats = memoryStats("""{"usage": 600, "limit": 1000}""")

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 600
        memoryUsage.usagePercent shouldBe (60.0 plusOrMinus 0.0001)
    }

    @Test
    fun `reports nothing used when docker sends no memory stats`() {
        // Given
        val stats = memoryStats("""{}""")

        // When
        val memoryUsage = stats.asMemoryUsage()

        // Then
        memoryUsage.usageBytes shouldBe 0
        memoryUsage.limitBytes shouldBe 0
        memoryUsage.usagePercent shouldBe 0.0
    }

    @Test
    fun `reports the image the container was created from once its tag points at another image`() {
        // Given
        val imageId = "sha256:d9e853e87e55526f6b2917df91a2115c36dd7c696a35be12163d44e6e2a4b6bc"
        val container = listedContainer(image = imageId, imageId = imageId)

        // When
        val converted = container.asContainer(emptyConfig, null, "searxng/searxng:latest")

        // Then
        converted.image shouldBe "searxng/searxng:latest"
    }

    @ParameterizedTest
    @CsvSource(
        "searxng/searxng:latest, searxng/searxng:latest",
        "docker.io/searxng/searxng, docker.io/searxng/searxng:latest"
    )
    fun `keeps the image docker lists while the tag still points at the container's image`(
        listed: String,
        createdFrom: String
    ) {
        // Given
        val container = listedContainer(image = listed, imageId = "sha256:a826")

        // When
        val converted = container.asContainer(emptyConfig, null, createdFrom)

        // Then
        converted.image shouldBe listed
    }

    @Test
    fun `keeps the image id when inspect does not say what the container was created from`() {
        // Given
        val container = listedContainer(image = "sha256:a826", imageId = "sha256:a826")

        // When
        val converted = container.asContainer(emptyConfig, null, null)

        // Then
        converted.image shouldBe "sha256:a826"
    }
}
