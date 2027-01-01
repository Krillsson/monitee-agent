package com.krillsson.sysapi.core.check

import com.krillsson.monitee.process.CommandLookup
import com.krillsson.monitee.process.ProcessCommandRunner
import com.krillsson.sysapi.core.domain.system.Platform
import org.springframework.stereotype.Component

@Component
class Ping(val platform: Platform) {

    companion object {
        const val COMMAND = "ping"
        private const val GRACE_SECONDS = 2L

        private val ROUND_TRIP_TIME = Regex("""[=<]\s*(\d+(?:[.,]\d+)?)\s*ms""")

        fun roundTripMillis(output: String): Double? = ROUND_TRIP_TIME.find(output)
            ?.groupValues
            ?.get(1)
            ?.replace(',', '.')
            ?.toDoubleOrNull()
    }

    private enum class Flavour { IPUTILS, BSD, WINDOWS }

    private val flavour = when (platform) {
        Platform.WINDOWS, Platform.WINDOWSCE -> Flavour.WINDOWS
        Platform.LINUX, Platform.ANDROID, Platform.GNU -> Flavour.IPUTILS
        Platform.MACOS, Platform.FREEBSD, Platform.OPENBSD, Platform.NETBSD, Platform.KFREEBSD -> Flavour.BSD
        else -> null
    }

    val supported = flavour != null

    fun installed(): Boolean = flavour != null && CommandLookup.isOnPath(COMMAND)

    fun command(host: String, timeoutSeconds: Int): List<String>? = when (flavour) {
        Flavour.IPUTILS -> listOf(COMMAND, "-n", "-c", "1", "-W", "$timeoutSeconds", host)
        Flavour.BSD -> listOf(COMMAND, "-n", "-c", "1", "-t", "$timeoutSeconds", host)
        Flavour.WINDOWS -> listOf(COMMAND, "-n", "1", "-w", "${timeoutSeconds * 1000}", host)
        null -> null
    }

    fun run(host: String, timeoutSeconds: Int): Result<String> {
        if (!CheckHost.isValid(host)) {
            return Result.failure(IllegalArgumentException("\"$host\" is not a host name or address"))
        }
        val command = command(host, timeoutSeconds)
            ?: return Result.failure(UnsupportedOperationException("No ping command for $platform"))
        return Result.success(ProcessCommandRunner(timeoutSeconds + GRACE_SECONDS).run(command).stdout)
    }
}
