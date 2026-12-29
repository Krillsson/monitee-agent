package com.krillsson.monitee.process

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

data class CommandResult(val exitCode: Int, val stdout: String, val stderr: String = "") {
    val succeeded: Boolean
        get() = exitCode == 0

    val output: String
        get() = stdout + stderr
}

fun interface CommandRunner {
    fun run(command: List<String>): CommandResult
}

class ProcessCommandRunner(private val timeoutSeconds: Long = 30) : CommandRunner {

    override fun run(command: List<String>): CommandResult = try {
        val process = ProcessBuilder(command).start()
        process.outputStream.close()
        val stdout = readInBackground(process.inputStream)
        val stderr = readInBackground(process.errorStream)
        val exited = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        when {
            exited -> CommandResult(process.exitValue(), stdout.await(), stderr.await())
            else -> {
                process.destroyForcibly()
                CommandResult(TIMED_OUT, stdout.await(), stderr.await())
            }
        }
    } catch (exception: IOException) {
        CommandResult(NOT_STARTED, "", exception.message.orEmpty())
    }

    private fun readInBackground(stream: InputStream): FutureTask<String> =
        FutureTask { stream.bufferedReader().use { it.readText() } }
            .also { task -> thread(isDaemon = true) { task.run() } }

    // A child the program started can keep the pipe open after the program itself is gone.
    private fun FutureTask<String>.await(): String = try {
        get(DRAIN_SECONDS, TimeUnit.SECONDS)
    } catch (exception: TimeoutException) {
        ""
    }

    companion object {
        const val TIMED_OUT = -1
        const val NOT_STARTED = -2
        private const val DRAIN_SECONDS = 2L
    }
}
