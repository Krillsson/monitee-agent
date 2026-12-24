package com.krillsson.monitee.desktop.service

sealed interface ServiceState {
    data object NotInstalled : ServiceState
    data object Stopped : ServiceState
    data object Starting : ServiceState
    data class Running(val restarts: Int = 0) : ServiceState
    data object Stopping : ServiceState
    data class Failing(val reason: String) : ServiceState
    data class Unknown(val reason: String) : ServiceState
}

data class ServiceActions(val canStart: Boolean, val canStop: Boolean, val canRestart: Boolean)

fun ServiceState.actions(): ServiceActions = when (this) {
    ServiceState.Stopped -> ServiceActions(canStart = true, canStop = false, canRestart = false)
    is ServiceState.Failing -> ServiceActions(canStart = true, canStop = true, canRestart = true)
    ServiceState.Starting, is ServiceState.Running -> ServiceActions(canStart = false, canStop = true, canRestart = true)
    ServiceState.NotInstalled, ServiceState.Stopping, is ServiceState.Unknown -> ServiceActions(canStart = false, canStop = false, canRestart = false)
}
