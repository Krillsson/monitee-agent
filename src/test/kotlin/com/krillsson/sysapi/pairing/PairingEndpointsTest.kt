package com.krillsson.sysapi.pairing

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import com.krillsson.sysapi.core.domain.network.NetworkInterface
import java.net.InetAddress

class PairingEndpointsTest {

    private fun address(value: String) = InetAddress.getByName(value)

    private fun nic(name: String, vararg ipv4: String, loopback: Boolean = false) =
        NetworkInterface(name, name, "", 0, 1500, loopback, ipv4.toList(), emptyList())

    @Test
    fun `lists the default route address first and then the other real interfaces`() {
        // Given
        val interfaces = listOf(
            nic("lo", "127.0.0.1", loopback = true),
            nic("eth0", "192.168.1.10"),
            nic("eth1", "10.20.0.5"),
            nic("tailscale0", "100.101.102.103"),
            nic("wlan0", "169.254.3.4")
        )

        // When
        val local = PairingEndpoints.local(emptyList(), address("192.168.1.10"), interfaces, 8443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:8443", "10.20.0.5:8443", "100.101.102.103:8443")
    }

    @ParameterizedTest
    @CsvSource(
        "docker0", "br-0123456789ab", "veth1a2b3c", "podman0", "virbr0", "lxcbr0", "lxdbr0",
        "vnet3", "tap100i0", "fwbr100i0", "fwln100i0", "fwpr100p0", "cni0", "flannel.1", "cali1a2b3c4d", "kube-ipvs0"
    )
    fun `leaves out container and virtual machine bridges`(name: String) {
        // When
        val local = PairingEndpoints.local(emptyList(), address("192.168.1.10"), listOf(nic(name, "172.18.0.1")), 8443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:8443")
    }

    @ParameterizedTest
    @CsvSource("br0", "vmbr0", "bond0", "eno1")
    fun `keeps the host's own bridges and bonds`(name: String) {
        // When
        val local = PairingEndpoints.local(emptyList(), null, listOf(nic(name, "192.168.1.10")), 8443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:8443")
    }

    @Test
    fun `uses the advertised addresses instead of the detected one`() {
        // When
        val local = PairingEndpoints.local(listOf("192.168.1.10:8443"), address("172.17.0.2"), listOf(nic("eth0", "10.0.0.2")), 8443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:8443")
    }

    @Test
    fun `uses the detected address with the server port`() {
        // When
        val local = PairingEndpoints.local(emptyList(), address("192.168.1.10"), emptyList(), 9443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:9443")
    }

    @ParameterizedTest
    @CsvSource("127.0.0.1", "127.0.1.1", "0.0.0.0", "::1")
    fun `has no local endpoint when only a loopback address was found`(detected: String) {
        // When
        val local = PairingEndpoints.local(emptyList(), address(detected), emptyList(), 8443, https = true)

        // Then
        local.shouldBeEmpty()
    }

    @Test
    fun `writes plain http endpoints with their scheme`() {
        // When
        val endpoint = PairingEndpoints.endpoint(address("192.168.1.10"), 8080, https = false)

        // Then
        endpoint shouldBe "http://192.168.1.10:8080"
    }

    @Test
    fun `puts ipv6 addresses in brackets without the zone`() {
        // When
        val endpoint = PairingEndpoints.endpoint(address("fe80::1%1"), 8443, https = true)

        // Then
        endpoint shouldBe "[fe80:0:0:0:0:0:0:1]:8443"
    }

    @Test
    fun `uses the configured remote addresses over the router's`() {
        // When
        val remote = PairingEndpoints.remote(listOf("nas.example.org:8443"), address("203.0.113.7"), 8443, https = true)

        // Then
        remote shouldBe listOf("nas.example.org:8443")
    }

    @Test
    fun `uses the router's external address when upnp opened the port`() {
        // When
        val remote = PairingEndpoints.remote(emptyList(), address("203.0.113.7"), 8443, https = true)

        // Then
        remote shouldBe listOf("203.0.113.7:8443")
    }

    @Test
    fun `has no remote endpoint without a port mapping`() {
        // When
        val remote = PairingEndpoints.remote(emptyList(), null, null, https = true)

        // Then
        remote.shouldBeEmpty()
    }

    @ParameterizedTest
    @CsvSource(
        "203.0.113.7, true",
        "2001:db8::1, true",
        "100.63.255.255, true",
        "100.128.0.1, true",
        "192.168.1.1, false",
        "10.20.0.1, false",
        "172.16.0.1, false",
        "100.64.0.1, false",
        "100.127.255.254, false",
        "169.254.1.1, false",
        "127.0.0.1, false",
        "fd00::5, false",
        "fe80::1, false",
    )
    fun `only treats an address the internet can reach as public`(value: String, public: Boolean) {
        // When
        val result = PairingEndpoints.isPublic(address(value))

        // Then
        result shouldBe public
    }
}
