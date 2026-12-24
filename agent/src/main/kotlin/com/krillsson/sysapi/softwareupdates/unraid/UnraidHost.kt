package com.krillsson.sysapi.softwareupdates.unraid

import org.springframework.stereotype.Component
import java.io.File

@Component
class UnraidHost(
    private val varIni: File = File("/var/local/emhttp/var.ini"),
    val pluginsDirectory: File = File("/boot/config/plugins")
) {
    fun isUnraid(): Boolean = varIni.isFile

    fun osVersion(): String? = varIni.takeIf { it.isFile }?.readLines()?.let { UnraidVersions.fromVarIni(it) }

    fun canReadPlugins(): Boolean = pluginsDirectory.isDirectory
}
