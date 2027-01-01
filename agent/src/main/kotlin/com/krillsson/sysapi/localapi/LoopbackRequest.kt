package com.krillsson.sysapi.localapi

import java.net.InetAddress

object LoopbackRequest {

    private val loopbackHosts = setOf("localhost", "127.0.0.1", "[::1]")
    private val forwardingHeaders = setOf("forwarded", "x-forwarded-for", "x-forwarded-host", "x-real-ip")

    fun isAllowed(remoteAddress: String, host: String?, headerNames: Collection<String>): Boolean =
        isLoopback(remoteAddress) &&
            host?.let { hostName(it) } in loopbackHosts &&
            headerNames.none { it.lowercase() in forwardingHeaders }

    private fun isLoopback(address: String): Boolean =
        runCatching { InetAddress.getByName(address).isLoopbackAddress }.getOrDefault(false)

    private fun hostName(host: String): String {
        val lowercase = host.trim().lowercase()
        return when {
            lowercase.startsWith("[") -> lowercase.substringBefore("]") + "]"
            else -> lowercase.substringBefore(":")
        }
    }
}
