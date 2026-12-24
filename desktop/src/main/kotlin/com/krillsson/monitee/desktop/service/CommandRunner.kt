package com.krillsson.monitee.desktop.service

import java.util.concurrent.TimeUnit

data class CommandResult(val exitCode: Int, val output: String) {
    val succeeded: Boolean
        get() = exitCode == 0
}

fun interface CommandRunner {
    fun run(command: List<String>): CommandResult
}

class ProcessCommandRunner(private val timeoutSeconds: Long = 30) : CommandRunner {

    override fun run(command: List<String>): CommandResult = try {
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        when {
            process.waitFor(timeoutSeconds, TimeUnit.SECONDS) -> CommandResult(process.exitValue(), output)
            else -> {
                process.destroyForcibly()
                CommandResult(TIMED_OUT, output)
            }
        }
    } catch (exception: java.io.IOException) {
        CommandResult(NOT_STARTED, exception.message.orEmpty())
    }

    companion object {
        const val TIMED_OUT = -1
        const val NOT_STARTED = -2
    }
}
