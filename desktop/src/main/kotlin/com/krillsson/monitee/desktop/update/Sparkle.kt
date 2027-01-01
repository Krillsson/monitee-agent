package com.krillsson.monitee.desktop.update

import java.io.File

fun interface Sparkle {
    fun checkForUpdates(): Boolean

    companion object {
        private const val LIBRARY = "Frameworks/libmonitee-sparkle.dylib"

        fun library(appPath: String?): File? = appPath
            ?.let { File(it).absoluteFile.parentFile?.parentFile?.resolve(LIBRARY) }
            ?.takeIf { it.isFile }
    }
}

class SparkleBridge(private val library: File) : Sparkle {

    private val loaded: Boolean by lazy {
        try {
            System.load(library.path)
            true
        } catch (error: UnsatisfiedLinkError) {
            false
        }
    }

    override fun checkForUpdates(): Boolean {
        if (loaded) {
            showUpdate()
        }
        return loaded
    }

    private external fun showUpdate()
}
