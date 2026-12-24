package com.krillsson.monitee.desktop.status

import com.krillsson.monitee.desktop.agent.AgentLifecycle
import com.krillsson.monitee.desktop.agent.AgentProbe
import com.krillsson.monitee.desktop.service.ServiceState
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.Instant

class StatusTrackerTest {

    private val now = Instant.parse("2026-12-24T10:00:00Z")

    @ParameterizedTest
    @MethodSource("observations")
    fun `combines the service manager and the agent into one status`(service: ServiceState, probe: AgentProbe, expected: DisplayStatus) {
        // When
        val status = StatusTracker().observe(service, probe, now)

        // Then
        status.display shouldBe expected
    }

    @Test
    fun `calls an active service that never answers not responding`() {
        // Given
        val tracker = StatusTracker(notRespondingAfter = Duration.ofMinutes(2))
        tracker.observe(ServiceState.Running(), AgentProbe.Unreachable, now)

        // When
        val status = tracker.observe(ServiceState.Running(), AgentProbe.Unreachable, now.plus(Duration.ofMinutes(2)))

        // Then
        status.display shouldBe DisplayStatus.NOT_RESPONDING
    }

    @Test
    fun `starts counting again once the agent has answered`() {
        // Given
        val tracker = StatusTracker(notRespondingAfter = Duration.ofMinutes(2))
        tracker.observe(ServiceState.Running(), AgentProbe.Unreachable, now)
        tracker.observe(ServiceState.Running(), reported("RUNNING"), now.plus(Duration.ofMinutes(1)))

        // When
        val status = tracker.observe(ServiceState.Running(), AgentProbe.Unreachable, now.plus(Duration.ofMinutes(3)))

        // Then
        status.display shouldBe DisplayStatus.STARTING
    }

    companion object {
        private fun reported(state: String) =
            AgentProbe.Reported(AgentLifecycle("0.52.0", "4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13", state, "2026-12-24T09:59:00Z"))

        @JvmStatic
        fun observations(): List<Array<Any>> = listOf(
            arrayOf(ServiceState.NotInstalled, AgentProbe.Unreachable, DisplayStatus.NOT_INSTALLED),
            arrayOf(ServiceState.Stopped, AgentProbe.Unreachable, DisplayStatus.STOPPED),
            arrayOf(ServiceState.Running(), AgentProbe.Unreachable, DisplayStatus.STARTING),
            arrayOf(ServiceState.Starting, AgentProbe.Unreachable, DisplayStatus.STARTING),
            arrayOf(ServiceState.Running(), reported("STARTING"), DisplayStatus.STARTING),
            arrayOf(ServiceState.Running(), reported("RUNNING"), DisplayStatus.RUNNING),
            arrayOf(ServiceState.Running(), reported("STOPPING"), DisplayStatus.STOPPING),
            arrayOf(ServiceState.Stopping, AgentProbe.Unreachable, DisplayStatus.STOPPING),
            arrayOf(ServiceState.Failing("crashed"), AgentProbe.Unreachable, DisplayStatus.FAILED),
            arrayOf(ServiceState.Running(restarts = 4), AgentProbe.Unreachable, DisplayStatus.FAILED),
            arrayOf(ServiceState.Running(restarts = 4), reported("RUNNING"), DisplayStatus.RUNNING),
            arrayOf(ServiceState.NotInstalled, reported("RUNNING"), DisplayStatus.RUNNING),
            arrayOf(ServiceState.Unknown("no systemctl"), AgentProbe.Unreachable, DisplayStatus.UNKNOWN)
        )
    }
}
