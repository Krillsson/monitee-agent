package com.krillsson.sysapi.localapi

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class LoopbackRequestTest {

    @ParameterizedTest
    @CsvSource(
        "127.0.0.1, true",
        "0:0:0:0:0:0:0:1, true",
        "::1, true",
        "::ffff:127.0.0.1, true",
        "192.168.1.10, false",
        "172.17.0.1, false",
        "fd00::5, false"
    )
    fun `only lets in requests from this machine`(remoteAddress: String, allowed: Boolean) {
        // When
        val result = LoopbackRequest.isAllowed(remoteAddress, "127.0.0.1:8443", emptyList())

        // Then
        result shouldBe allowed
    }

    @ParameterizedTest
    @CsvSource(
        "127.0.0.1:8443, true",
        "127.0.0.1, true",
        "localhost:8080, true",
        "LOCALHOST, true",
        "[::1]:8443, true",
        "[::1], true",
        "nas.example:8443, false",
        "192.168.1.10:8443, false",
        "127.0.0.1.example:8443, false"
    )
    fun `only answers a request addressed to the loopback name`(host: String, allowed: Boolean) {
        // When
        val result = LoopbackRequest.isAllowed("127.0.0.1", host, emptyList())

        // Then
        result shouldBe allowed
    }

    @Test
    fun `refuses a request without a host`() {
        // When
        val result = LoopbackRequest.isAllowed("127.0.0.1", null, emptyList())

        // Then
        result shouldBe false
    }

    @ParameterizedTest
    @ValueSource(strings = ["X-Forwarded-For", "x-real-ip", "Forwarded", "X-Forwarded-Host"])
    fun `refuses a request a reverse proxy passed on`(header: String) {
        // When
        val result = LoopbackRequest.isAllowed("127.0.0.1", "127.0.0.1:8443", listOf("Accept", header))

        // Then
        result shouldBe false
    }
}
