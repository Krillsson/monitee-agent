package com.krillsson.monitee.desktop.service

enum class ServiceAction(val label: String) {
    START("Start"),
    STOP("Stop"),
    RESTART("Restart");

    fun perform(controller: ServiceController): String? {
        val result = when (this) {
            START -> controller.start()
            STOP -> controller.stop()
            RESTART -> controller.restart()
        }
        return when {
            result.succeeded -> null
            else -> "$label failed: ${result.output.trim().ifEmpty { "exit code ${result.exitCode}" }}"
        }
    }

    fun isAllowed(actions: ServiceActions): Boolean = when (this) {
        START -> actions.canStart
        STOP -> actions.canStop
        RESTART -> actions.canRestart
    }
}
