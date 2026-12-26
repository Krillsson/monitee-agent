package com.krillsson.monitee.desktop.agent

import kotlinx.serialization.Serializable

@Serializable
data class LifecycleEvent(val timestamp: String, val state: String)

@Serializable
data class AgentLifecycle(
    val version: String,
    val serverId: String,
    val state: String,
    val since: String,
    val events: List<LifecycleEvent> = emptyList(),
    val availableUpdate: String? = null
) {
    val isRunning: Boolean
        get() = state == "RUNNING"

    val isStopping: Boolean
        get() = state == "STOPPING"
}

@Serializable
data class Pairing(val uri: String? = null)

sealed interface AgentProbe {
    data object Unreachable : AgentProbe
    data class Reported(val lifecycle: AgentLifecycle) : AgentProbe
}
