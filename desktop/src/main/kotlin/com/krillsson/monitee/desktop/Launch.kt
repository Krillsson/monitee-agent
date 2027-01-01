package com.krillsson.monitee.desktop

import dev.nucleusframework.core.runtime.SingleInstanceManager
import java.nio.file.Path

object Launch {

    const val IN_TRAY = "--in-tray"

    fun opensWindow(args: List<String>, osName: String, trayAvailable: Boolean): Boolean = when {
        !trayAvailable -> true
        isMac(osName) -> false
        else -> IN_TRAY !in args
    }

    fun isOnlyInstance(osName: String, onOpenRequested: () -> Unit): Boolean = when {
        isMac(osName) -> true
        else -> {
            SingleInstanceManager.configuration = SingleInstanceManager.Configuration(
                lockFilesDir = lockDirectory(System.getenv("XDG_RUNTIME_DIR"), System.getProperty("java.io.tmpdir"))
            )
            SingleInstanceManager.isSingleInstance { onOpenRequested() }
        }
    }

    fun handOverToNextInstance() = SingleInstanceManager.releaseForHandoff()

    fun lockDirectory(runtimeDirectory: String?, temporaryDirectory: String): Path =
        Path.of(runtimeDirectory?.takeIf { it.isNotBlank() } ?: temporaryDirectory)

    private fun isMac(osName: String) = osName.lowercase().startsWith("mac")
}
