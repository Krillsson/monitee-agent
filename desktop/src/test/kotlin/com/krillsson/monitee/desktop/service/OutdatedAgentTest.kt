package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.desktop.agent.AgentLifecycle
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class OutdatedAgentTest {

    private val appService: AppServiceController = mockk()
    private val appVersion = ReleaseVersion(0, 53, 0)

    private fun status(agentVersion: String, display: DisplayStatus = DisplayStatus.RUNNING) = AgentStatus(
        display,
        ServiceState.Running(),
        AgentLifecycle(version = agentVersion, serverId = "c0ffee", state = "RUNNING", since = "2026-12-27T08:12:41Z", events = emptyList()),
        null
    )

    @ParameterizedTest
    @CsvSource(
        "0.52.0, RUNNING, true",
        "0.53.0, RUNNING, false",
        "0.54.0, RUNNING, false",
        "unknown, RUNNING, false",
        "0.52.0, STARTING, false",
        "0.52.0, STOPPING, false",
    )
    fun `restarts a running agent that is older than the app`(agentVersion: String, display: DisplayStatus, expected: Boolean) {
        // When
        val needsRestart = OutdatedAgent(appService, appVersion).needsRestart(status(agentVersion, display))

        // Then
        needsRestart shouldBe expected
    }

    @Test
    fun `restarts it only once`() {
        // Given
        val outdatedAgent = OutdatedAgent(appService, appVersion)

        // When
        val answers = List(2) { outdatedAgent.needsRestart(status("0.52.0")) }

        // Then
        answers shouldBe listOf(true, false)
    }

    @Test
    fun `leaves an agent the app does not ship alone`() {
        // Given
        val zipService: LaunchdServiceController = mockk()

        // When
        val needsRestart = OutdatedAgent(zipService, appVersion).needsRestart(status("0.52.0"))

        // Then
        needsRestart shouldBe false
    }
}
