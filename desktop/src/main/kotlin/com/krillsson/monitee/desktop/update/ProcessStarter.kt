package com.krillsson.monitee.desktop.update

import java.io.IOException

fun interface ProcessStarter {
    fun start(command: List<String>): Boolean
}

class DetachedProcessStarter : ProcessStarter {

    override fun start(command: List<String>): Boolean = try {
        ProcessBuilder(command)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        true
    } catch (exception: IOException) {
        false
    }
}
