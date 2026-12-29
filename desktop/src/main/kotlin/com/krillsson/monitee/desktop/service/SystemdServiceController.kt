package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner

class SystemdServiceController(private val runner: CommandRunner) : ServiceController {

    override fun state(): ServiceState {
        val result = runner.run(listOf("systemctl", "show", UNIT, "--property=LoadState,ActiveState,SubState,NRestarts"))
        return when {
            result.succeeded -> SystemdShow.parse(result.output)
            else -> ServiceState.Unknown(result.output.trim())
        }
    }

    override fun start(): CommandResult = runner.run(listOf("systemctl", "start", UNIT))

    override fun stop(): CommandResult = runner.run(listOf("systemctl", "stop", UNIT))

    override fun restart(): CommandResult = runner.run(listOf("systemctl", "restart", UNIT))

    companion object {
        const val UNIT = "sys-api.service"
    }
}

object SystemdShow {

    fun parse(output: String): ServiceState {
        val properties = output.lineSequence()
            .filter { it.contains('=') }
            .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
        val restarts = properties["NRestarts"]?.toIntOrNull() ?: 0
        val activeState = properties["ActiveState"]
        val subState = properties["SubState"]
        return when {
            properties["LoadState"] == "not-found" -> ServiceState.NotInstalled
            activeState == "active" || activeState == "reloading" -> ServiceState.Running(restarts)
            activeState == "activating" && subState == "auto-restart" -> ServiceState.Failing("Restarting after it stopped unexpectedly ($restarts restarts)")
            activeState == "activating" -> ServiceState.Starting
            activeState == "deactivating" -> ServiceState.Stopping
            activeState == "failed" -> ServiceState.Failing("The service failed")
            activeState == "inactive" -> ServiceState.Stopped
            else -> ServiceState.Unknown("systemd reports $activeState/$subState")
        }
    }
}
