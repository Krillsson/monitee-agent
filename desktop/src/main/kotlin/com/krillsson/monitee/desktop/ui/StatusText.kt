package com.krillsson.monitee.desktop.ui

import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

fun statusSummary(status: AgentStatus): String? = status.detail ?: when (status.display) {
    DisplayStatus.NOT_INSTALLED -> "The agent service is not installed on this computer."
    DisplayStatus.STOPPED -> "Start it so the app can reach this computer."
    DisplayStatus.STARTING -> if (status.lifecycle == null) "Waiting for the agent to answer." else null
    DisplayStatus.NOT_RESPONDING -> "The service runs but the agent does not answer."
    DisplayStatus.UNKNOWN -> "The state of the agent service could not be read."
    DisplayStatus.RUNNING, DisplayStatus.STOPPING, DisplayStatus.FAILED -> null
}

fun lifecycleStateLabel(state: String): String = state.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase(Locale.ROOT) }

fun moment(timestamp: String, now: ZonedDateTime, locale: Locale, clockStyle: FormatStyle = FormatStyle.SHORT): String {
    val instant = runCatching { Instant.parse(timestamp) }.getOrNull()
    val time = instant?.atZone(now.zone)
    val clock = DateTimeFormatter.ofLocalizedTime(clockStyle).withLocale(locale)
    return when {
        time == null -> timestamp
        time.toLocalDate() == now.toLocalDate() -> time.format(clock)
        time.year == now.year -> "${time.format(DateTimeFormatter.ofPattern("d MMM", locale))}, ${time.format(clock)}"
        else -> time.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    }
}
