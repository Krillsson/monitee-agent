package com.krillsson.monitee.desktop.service

interface ServiceController {
    fun state(): ServiceState
    fun start(): CommandResult
    fun stop(): CommandResult
    fun restart(): CommandResult

    companion object {
        fun forCurrentOs(runner: CommandRunner = ProcessCommandRunner()): ServiceController {
            val os = System.getProperty("os.name").lowercase()
            return when {
                os.startsWith("windows") -> WindowsServiceController(runner)
                os.startsWith("mac") -> LaunchdServiceController(runner)
                else -> SystemdServiceController(runner)
            }
        }
    }
}
