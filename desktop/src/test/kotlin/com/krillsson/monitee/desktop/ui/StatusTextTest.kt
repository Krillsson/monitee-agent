package com.krillsson.monitee.desktop.ui

import com.krillsson.monitee.desktop.agent.AgentLifecycle
import com.krillsson.monitee.desktop.service.ServiceState
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.ZonedDateTime
import java.time.format.FormatStyle
import java.util.Locale

class StatusTextTest {

    private val now = ZonedDateTime.parse("2026-12-27T14:30:00+01:00[Europe/Stockholm]")
    private val lifecycle = AgentLifecycle("0.52.0", "id", "STARTING", "2026-12-27T08:12:41Z")

    @ParameterizedTest
    @CsvSource(
        "2026-12-27T08:12:41Z, SHORT, 09:12",
        "2026-12-27T08:12:41Z, MEDIUM, 09:12:41",
        "2026-12-26T23:30:00Z, SHORT, 00:30",
        "2026-12-26T21:03:19Z, SHORT, '26 Dec, 22:03'",
        "2025-06-01T10:00:00Z, SHORT, 1 Jun 2025",
        "yesterday, SHORT, yesterday",
    )
    fun `shows a time today, adds the date on other days and the year in other years`(timestamp: String, style: FormatStyle, expected: String) {
        // When
        val shown = moment(timestamp, now, Locale.UK, style)

        // Then
        shown shouldBe expected
    }

    @Test
    fun `prefers the service detail over the summary of the status`() {
        // Given
        val status = AgentStatus(DisplayStatus.FAILED, ServiceState.Failing("exited with code 1"), null, "exited with code 1")

        // When
        val summary = statusSummary(status)

        // Then
        summary shouldBe "exited with code 1"
    }

    @Test
    fun `waits for the agent only until it reports in`() {
        // Given
        val silent = AgentStatus(DisplayStatus.STARTING, ServiceState.Starting, null, null)
        val reporting = silent.copy(lifecycle = lifecycle)

        // When
        val summaries = listOf(statusSummary(silent), statusSummary(reporting))

        // Then
        summaries shouldBe listOf("Waiting for the agent to answer.", null)
    }

    @ParameterizedTest
    @CsvSource("RUNNING, Running", "STOPPING, Stopping", "STARTING, Starting")
    fun `names lifecycle states in sentence case`(state: String, expected: String) {
        // When
        val label = lifecycleStateLabel(state)

        // Then
        label shouldBe expected
    }
}
