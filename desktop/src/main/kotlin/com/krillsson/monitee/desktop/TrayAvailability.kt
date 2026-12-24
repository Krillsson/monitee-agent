package com.krillsson.monitee.desktop

import com.krillsson.monitee.desktop.service.CommandResult
import com.krillsson.monitee.desktop.service.CommandRunner

object TrayAvailability {

    private val hostRegisteredQuery = listOf(
        "busctl", "--user", "get-property",
        "org.kde.StatusNotifierWatcher", "/StatusNotifierWatcher",
        "org.kde.StatusNotifierWatcher", "IsStatusNotifierHostRegistered"
    )

    fun check(runner: CommandRunner, osName: String): Boolean = when {
        osName.lowercase().startsWith("linux") -> hostRegistered(runner.run(hostRegisteredQuery))
        else -> true
    }

    fun hostRegistered(result: CommandResult): Boolean = result.succeeded && result.output.trim() == "b true"
}
