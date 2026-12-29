package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import java.io.File

class LaunchdServiceController(
    private val runner: CommandRunner,
    private val plist: File = File(PLIST)
) : ServiceController {

    override fun state(): ServiceState =
        LaunchctlPrint.parse(runner.run(listOf("launchctl", "print", "system/$LABEL")), plist.exists())

    override fun start(): CommandResult =
        runner.run(listOf("sudo", "-n", "/bin/launchctl", "bootstrap", "system", PLIST))

    override fun stop(): CommandResult =
        runner.run(listOf("sudo", "-n", "/bin/launchctl", "bootout", "system/$LABEL"))

    override fun restart(): CommandResult {
        val stopped = stop()
        return when {
            stopped.succeeded -> start()
            else -> stopped
        }
    }

    companion object {
        const val LABEL = "com.krillsson.monitee.agent"
        const val PLIST = "/Library/LaunchDaemons/$LABEL.plist"
    }
}

object LaunchctlPrint {

    private const val SERVICE_NOT_FOUND = 113
    private val state = Regex("""^\s*state = (.+)$""", RegexOption.MULTILINE)
    private val runs = Regex("""^\s*runs = (\d+)$""", RegexOption.MULTILINE)
    private val lastExitCode = Regex("""^\s*last exit code = (.+)$""", RegexOption.MULTILINE)

    fun parse(result: CommandResult, plistInstalled: Boolean): ServiceState {
        val serviceState = state.find(result.output)?.groupValues?.get(1)?.trim()
        val restarts = ((runs.find(result.output)?.groupValues?.get(1)?.toInt() ?: 1) - 1).coerceAtLeast(0)
        val exitCode = lastExitCode.find(result.output)?.groupValues?.get(1)?.trim()?.toIntOrNull() ?: 0
        return when {
            result.exitCode == SERVICE_NOT_FOUND && plistInstalled -> ServiceState.Stopped
            result.exitCode == SERVICE_NOT_FOUND -> ServiceState.NotInstalled
            serviceState == "running" -> ServiceState.Running(restarts)
            exitCode != 0 -> ServiceState.Failing("The agent exited with code $exitCode")
            serviceState == "not running" -> ServiceState.Stopped
            serviceState == "spawn scheduled" -> ServiceState.Starting
            else -> ServiceState.Unknown(result.output.trim())
        }
    }
}
