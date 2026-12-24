package com.krillsson.sysapi.notifications.localization

import com.krillsson.sysapi.core.domain.docker.Health
import com.krillsson.sysapi.core.domain.docker.HealthLogEntry
import com.krillsson.sysapi.docker.ContainerService
import com.krillsson.sysapi.docker.container
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class ContainerHealthEventFormatterTest {

    private val containerService: ContainerService = mockk()
    private val formatter = ContainerHealthEventFormatter(containerService)

    private fun healthCheck(output: String) = HealthLogEntry("start", "end", output, 1)

    @Test
    fun `quotes the last health check output on one line`() {
        // Given
        every { containerService.container("a1") } returns container("a1", "web").copy(
            health = Health("unhealthy", 3, listOf(healthCheck("old"), healthCheck("curl: (7) Failed to connect\n  to localhost port 80\n")))
        )

        // When
        val description = formatter.formatOngoingDescription("a1")

        // Then
        description shouldBe "Container web is unhealthy: curl: (7) Failed to connect to localhost port 80"
    }

    @Test
    fun `cuts a long health check output short`() {
        // Given
        every { containerService.container("a1") } returns container("a1", "web").copy(
            health = Health("unhealthy", 3, listOf(healthCheck("x".repeat(500))))
        )

        // When
        val description = formatter.formatOngoingDescription("a1")

        // Then
        description shouldBe "Container web is unhealthy: ${"x".repeat(199)}…"
    }

    @Test
    fun `falls back to the start of the id for a container that is gone`() {
        // Given
        every { containerService.container("0123456789abcdef") } returns null

        // When
        val ongoing = formatter.formatOngoingDescription("0123456789abcdef")
        val resolved = formatter.formatResolvedDescription("0123456789abcdef", "5 minutes")

        // Then
        ongoing shouldBe "Container 0123456789ab is unhealthy"
        resolved shouldBe "Container 0123456789ab is healthy again after 5 minutes"
    }
}
