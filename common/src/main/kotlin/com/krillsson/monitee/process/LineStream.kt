package com.krillsson.monitee.process

import java.io.IOException

class LineStream(command: List<String>) : AutoCloseable {

    private val process = ProcessBuilder(command).redirectErrorStream(true).start()

    @Volatile
    private var closed = false

    fun forEachLine(action: (String) -> Unit): Int {
        try {
            process.inputStream.bufferedReader().useLines { lines -> lines.forEach(action) }
        } catch (exception: IOException) {
            if (!closed) throw exception
        }
        return process.waitFor()
    }

    override fun close() {
        closed = true
        val started = process.descendants().toList()
        process.destroy()
        started.forEach { it.destroy() }
    }
}
