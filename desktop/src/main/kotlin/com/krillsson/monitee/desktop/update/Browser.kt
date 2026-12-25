package com.krillsson.monitee.desktop.update

class Browser(private val osName: String) {

    fun command(url: String): List<String> {
        val os = osName.lowercase()
        return when {
            os.startsWith("windows") -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
            os.startsWith("mac") -> listOf("open", url)
            else -> listOf("xdg-open", url)
        }
    }
}
