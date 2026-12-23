package com.krillsson.sysapi.pairing

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.net.InetAddress

class PairingEndpointsTest {

    private fun address(value: String) = InetAddress.getByName(value)

    @Test
    fun `uses the advertised addresses instead of the detected one`() {
        // When
        val local = PairingEndpoints.local(listOf("192.168.1.10:8443"), address("172.17.0.2"), 8443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:8443")
    }

    @Test
    fun `uses the detected address with the server port`() {
        // When
        val local = PairingEndpoints.local(emptyList(), address("192.168.1.10"), 9443, https = true)

        // Then
        local shouldBe listOf("192.168.1.10:9443")
    }

    @ParameterizedTest
    @CsvSource("127.0.0.1", "127.0.1.1", "0.0.0.0", "::1")
    fun `has no local endpoint when only a loopback address was found`(detected: String) {
        // When
        val local = PairingEndpoints.local(emptyList(), address(detected), 8443, https = true)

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
