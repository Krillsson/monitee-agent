package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner

class WindowsServiceController(private val runner: CommandRunner) : ServiceController {

    override fun state(): ServiceState = ScQuery.parse(runner.run(listOf("sc.exe", "query", SERVICE)))

    override fun start(): CommandResult = runner.run(listOf("sc.exe", "start", SERVICE))

    override fun stop(): CommandResult = runner.run(listOf("sc.exe", "stop", SERVICE))

    override fun restart(): CommandResult {
        stop()
        val deadline = System.nanoTime() + STOP_WAIT_NANOS
        while (state() !in setOf(ServiceState.Stopped, ServiceState.NotInstalled) && System.nanoTime() < deadline) {
            Thread.sleep(500)
        }
        return start()
    }

    companion object {
        const val SERVICE = "sys-api"
        private const val STOP_WAIT_NANOS = 90_000_000_000L
    }
}

object ScQuery {

    private const val SERVICE_DOES_NOT_EXIST = 1060
    private val cleanExitCodes = setOf(0, 1077)
    private val state = Regex("""STATE\s*:\s*(\d+)""")
    private val exitCode = Regex("""WIN32_EXIT_CODE\s*:\s*(\d+)""")

    fun parse(result: CommandResult): ServiceState {
        val code = state.find(result.output)?.groupValues?.get(1)?.toInt()
        val win32ExitCode = exitCode.find(result.output)?.groupValues?.get(1)?.toInt() ?: 0
        return when {
            result.exitCode == SERVICE_DOES_NOT_EXIST || result.output.contains("$SERVICE_DOES_NOT_EXIST:") -> ServiceState.NotInstalled
            code == 1 && win32ExitCode !in cleanExitCodes -> ServiceState.Failing("The service stopped with exit code $win32ExitCode")
            code == 1 -> ServiceState.Stopped
            code == 2 -> ServiceState.Starting
            code == 3 -> ServiceState.Stopping
            code == 4 -> ServiceState.Running()
            else -> ServiceState.Unknown(result.output.trim())
        }
    }
}
