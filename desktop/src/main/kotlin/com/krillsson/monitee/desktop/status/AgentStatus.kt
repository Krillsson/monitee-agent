package com.krillsson.monitee.desktop.status

import com.krillsson.monitee.desktop.agent.AgentLifecycle
import com.krillsson.monitee.desktop.agent.AgentProbe
import com.krillsson.monitee.desktop.service.ServiceState
import java.time.Duration
import java.time.Instant

enum class DisplayStatus(val label: String) {
    NOT_INSTALLED("Not installed"),
    STOPPED("Stopped"),
    STARTING("Starting"),
    RUNNING("Running"),
    STOPPING("Stopping"),
    NOT_RESPONDING("Not responding"),
    FAILED("Failed"),
    UNKNOWN("Unknown")
}

data class AgentStatus(
    val display: DisplayStatus,
    val service: ServiceState,
    val lifecycle: AgentLifecycle?,
    val detail: String?
)

class StatusTracker(private val notRespondingAfter: Duration = Duration.ofMinutes(2)) {

    private var unreachableSince: Instant? = null

    fun observe(service: ServiceState, probe: AgentProbe, now: Instant): AgentStatus {
        val serviceActive = service is ServiceState.Running || service == ServiceState.Starting
        unreachableSince = when {
            probe is AgentProbe.Unreachable && serviceActive -> unreachableSince ?: now
            else -> null
        }
        val silentFor = unreachableSince?.let { Duration.between(it, now) } ?: Duration.ZERO
        val lifecycle = (probe as? AgentProbe.Reported)?.lifecycle
        return AgentStatus(displayStatus(service, lifecycle, silentFor), service, lifecycle, detail(service))
    }

    private fun displayStatus(service: ServiceState, lifecycle: AgentLifecycle?, silentFor: Duration): DisplayStatus = when {
        lifecycle?.isRunning == true -> DisplayStatus.RUNNING
        lifecycle?.isStopping == true -> DisplayStatus.STOPPING
        lifecycle != null -> DisplayStatus.STARTING
        service is ServiceState.Failing -> DisplayStatus.FAILED
        service is ServiceState.Running && service.restarts > 0 -> DisplayStatus.FAILED
        service is ServiceState.Running || service == ServiceState.Starting ->
            if (silentFor >= notRespondingAfter) DisplayStatus.NOT_RESPONDING else DisplayStatus.STARTING
        service == ServiceState.Stopping -> DisplayStatus.STOPPING
        service == ServiceState.Stopped -> DisplayStatus.STOPPED
        service == ServiceState.NotInstalled -> DisplayStatus.NOT_INSTALLED
        else -> DisplayStatus.UNKNOWN
    }

    private fun detail(service: ServiceState): String? = when (service) {
        is ServiceState.Failing -> service.reason
        is ServiceState.Running -> if (service.restarts > 0) "Restarted ${service.restarts} times after stopping unexpectedly" else null
        is ServiceState.Unknown -> service.reason
        else -> null
    }
}
