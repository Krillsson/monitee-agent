package com.krillsson.monitee.process

class LineStream(command: List<String>) : AutoCloseable {

    private val process = ProcessBuilder(command).redirectErrorStream(true).start()

    fun forEachLine(action: (String) -> Unit): Int {
        process.inputStream.bufferedReader().useLines { lines -> lines.forEach(action) }
        return process.waitFor()
    }

    override fun close() {
        process.destroy()
    }
}
