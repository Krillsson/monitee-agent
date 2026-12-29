package com.krillsson.monitee.process

import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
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
        val stdout = Drain(process.inputStream)
        val stderr = Drain(process.errorStream)
        val exited = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        when {
            exited -> CommandResult(process.exitValue(), stdout.await(), stderr.await())
            else -> {
                val started = process.descendants().toList()
                process.destroyForcibly()
                started.forEach { it.destroyForcibly() }
                CommandResult(TIMED_OUT, stdout.await(), stderr.await())
            }
        }
    } catch (exception: IOException) {
        CommandResult(NOT_STARTED, "", exception.message.orEmpty())
    }

    private class Drain(stream: InputStream) {
        private val text = StringBuffer()
        private val reader = thread(isDaemon = true) {
            try {
                stream.bufferedReader().use { reader ->
                    val buffer = CharArray(BUFFER_SIZE)
                    generateSequence { reader.read(buffer) }
                        .takeWhile { it >= 0 }
                        .forEach { text.append(buffer, 0, it) }
                }
            } catch (exception: IOException) {
            }
        }

        // A child the program started can keep the pipe open after the program itself is gone.
        fun await(): String {
            reader.join(TimeUnit.SECONDS.toMillis(DRAIN_SECONDS))
            return text.toString()
        }
    }

    companion object {
        const val TIMED_OUT = -1
        const val NOT_STARTED = -2
        private const val DRAIN_SECONDS = 2L
        private const val BUFFER_SIZE = 8192
    }
}
