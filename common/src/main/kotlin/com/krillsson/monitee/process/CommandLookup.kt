package com.krillsson.monitee.process

import java.io.File

object CommandLookup {

    private const val DEFAULT_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
    private const val MAX_LENGTH = 255
    private val COMMAND_NAME = Regex("""[A-Za-z0-9][A-Za-z0-9._-]*""")

    fun isOnPath(command: String): Boolean =
        findOnPath(command, searchPath(System.getenv("PATH")), extensions(System.getenv("PATHEXT"))) != null

    private fun isCommandName(value: String) = value.length <= MAX_LENGTH && COMMAND_NAME.matches(value)

    fun searchPath(path: String?): String = path?.takeIf { it.isNotBlank() } ?: DEFAULT_PATH

    fun extensions(pathExt: String?): List<String> = pathExt
        ?.split(File.pathSeparator)
        ?.filter { it.isNotBlank() }
        .orEmpty()

    fun findOnPath(command: String, path: String, extensions: List<String> = emptyList()): File? {
        val names = listOf(command) + extensions.map { "$command$it" }
        return when {
            !isCommandName(command) -> null
            else -> path
                .split(File.pathSeparator)
                .filter { it.isNotBlank() }
                .flatMap { directory -> names.map { File(directory, it) } }
                .firstOrNull { it.isFile && it.canExecute() }
        }
    }
}
