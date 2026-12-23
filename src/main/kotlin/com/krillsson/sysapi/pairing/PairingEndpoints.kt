package com.krillsson.sysapi.pairing

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

object PairingEndpoints {

    fun local(advertised: List<String>, detected: InetAddress?, port: Int, https: Boolean): List<String> = when {
        advertised.isNotEmpty() -> advertised
        detected == null || detected.isLoopbackAddress || detected.isAnyLocalAddress -> emptyList()
        else -> listOf(endpoint(detected, port, https))
    }

    fun remote(configured: List<String>, externalAddress: InetAddress?, mappedPort: Int?, https: Boolean): List<String> =
        when {
            configured.isNotEmpty() -> configured
            externalAddress == null || mappedPort == null || !isPublic(externalAddress) -> emptyList()
            else -> listOf(endpoint(externalAddress, mappedPort, https))
        }

    fun isPublic(address: InetAddress): Boolean = !(address.isLoopbackAddress ||
            address.isAnyLocalAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isCarrierGradeNat() ||
            address.isUniqueLocal())

    fun endpoint(address: InetAddress, port: Int, https: Boolean): String {
        val host = when (address) {
            is Inet6Address -> "[${address.hostAddress.substringBefore('%')}]"
            else -> address.hostAddress
        }
        return if (https) "$host:$port" else "http://$host:$port"
    }

    private fun InetAddress.isCarrierGradeNat(): Boolean =
        this is Inet4Address && address[0] == 100.toByte() && (address[1].toInt() and 0xC0) == 0x40

    private fun InetAddress.isUniqueLocal(): Boolean =
        this is Inet6Address && (address[0].toInt() and 0xFE) == 0xFC
}
