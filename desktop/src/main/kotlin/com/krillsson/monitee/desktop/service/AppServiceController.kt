package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import java.io.File

class AppServiceController(
    private val runner: CommandRunner,
    private val helper: File
) : ServiceController {

    override fun state(): ServiceState {
        val status = runner.run(listOf(helper.path, "status"))
        return when (status.stdout.trim()) {
            ENABLED -> LaunchctlPrint.parse(runner.run(listOf("launchctl", "print", "system/${LaunchdServiceController.LABEL}")), plistInstalled = true)
            NOT_REGISTERED -> ServiceState.Stopped
            REQUIRES_APPROVAL -> ServiceState.Failing(APPROVAL_HINT)
            NOT_FOUND -> ServiceState.Unknown(NOT_FOUND_HINT)
            else -> ServiceState.Unknown(status.output.trim())
        }
    }

    override fun start(): CommandResult = runner.run(listOf(helper.path, "register"))

    override fun stop(): CommandResult = runner.run(listOf(helper.path, "unregister"))

    override fun restart(): CommandResult {
        val stopped = stop()
        return when {
            stopped.succeeded -> start()
            else -> stopped
        }
    }

    companion object {
        const val HELPER = "monitee-agent-helper"
        const val ENABLED = "enabled"
        const val NOT_REGISTERED = "not-registered"
        const val REQUIRES_APPROVAL = "requires-approval"
        const val NOT_FOUND = "not-found"
        const val APPROVAL_HINT = "Allow Monitee Agent under Login Items in System Settings"
        const val NOT_FOUND_HINT = "macOS cannot run the agent from this copy of the app, only from one signed with a Developer ID"

        fun helper(appPath: String?): File? = appPath
            ?.let { File(it).resolveSibling(HELPER) }
            ?.takeIf { it.canExecute() }
    }
}
