package com.krillsson.monitee.desktop.ui

import com.krillsson.monitee.desktop.service.ServiceState
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AgentTrayTest {

    private val status = AgentStatus(DisplayStatus.RUNNING, ServiceState.Unknown("test"), null, null)

    @Test
    fun `mentions an available update in the tooltip`() {
        // When
        val tooltips = listOf(trayTooltip(status, null), trayTooltip(status, ReleaseVersion(0, 53, 0)))

        // Then
        tooltips shouldBe listOf("Monitee agent: Running", "Monitee agent: Running, update to 0.53.0 available")
    }
}
