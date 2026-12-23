package com.krillsson.sysapi.pairing

import com.google.common.net.InetAddresses
import com.krillsson.sysapi.core.domain.network.NetworkInterface
import com.krillsson.sysapi.core.metrics.defaultimpl.ContainerNetworkInterfaces
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

object PairingEndpoints {

    private val virtualInterfaces = listOf(
        Regex("virbr[0-9]+"),
        Regex("lxcbr[0-9]+"),
        Regex("lxdbr[0-9]+"),
        Regex("vnet[0-9]+"),
        Regex("tap[0-9a-z]+"),
        Regex("fw(br|ln|pr)[0-9a-z]+"),
        Regex("cni[0-9]+"),
        Regex("flannel\\..+"),
        Regex("cali[0-9a-f]+"),
        Regex("kube-.+")
    )

    fun local(
        advertised: List<String>,
        detected: InetAddress?,
        interfaces: List<NetworkInterface>,
        port: Int,
        https: Boolean
    ): List<String> = when {
        advertised.isNotEmpty() -> advertised
        else -> (listOfNotNull(detected) + interfaceAddresses(interfaces))
            .filter { it.isUsableOnLan() }
            .distinct()
            .map { endpoint(it, port, https) }
    }

    private fun interfaceAddresses(interfaces: List<NetworkInterface>): List<InetAddress> = interfaces
        .filterNot { it.isLoopback || isVirtual(it.name) }
        .flatMap { it.ipv4 }
        .mapNotNull { runCatching { InetAddresses.forString(it) }.getOrNull() }

    private fun isVirtual(name: String) =
        ContainerNetworkInterfaces.matches(name) || virtualInterfaces.any { it.matches(name) }

    private fun InetAddress.isUsableOnLan(): Boolean =
        !(isLoopbackAddress || isAnyLocalAddress || isLinkLocalAddress)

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
