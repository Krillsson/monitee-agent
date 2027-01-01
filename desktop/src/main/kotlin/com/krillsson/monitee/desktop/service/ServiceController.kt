package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import com.krillsson.monitee.process.ProcessCommandRunner
import java.io.File

interface ServiceController {
    fun state(): ServiceState
    fun start(): CommandResult
    fun stop(): CommandResult
    fun restart(): CommandResult

    companion object {
        fun forCurrentOs(
            runner: CommandRunner = ProcessCommandRunner(),
            appPath: String? = System.getProperty("jpackage.app-path"),
            zipServiceInstalled: Boolean = File(LaunchdServiceController.PLIST).exists()
        ): ServiceController {
            val os = System.getProperty("os.name").lowercase()
            val helper = AppServiceController.helper(appPath)
            return when {
                os.startsWith("windows") -> WindowsServiceController(runner)
                os.startsWith("mac") && helper != null && !zipServiceInstalled -> AppServiceController(runner, helper)
                os.startsWith("mac") -> LaunchdServiceController(runner)
                else -> SystemdServiceController(runner)
            }
        }
    }
}
