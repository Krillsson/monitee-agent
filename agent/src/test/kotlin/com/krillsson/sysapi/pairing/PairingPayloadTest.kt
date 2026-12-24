package com.krillsson.sysapi.pairing

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.util.UUID

class PairingPayloadTest {

    private val payload = PairingPayload(
        serverId = UUID.fromString("4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13"),
        certificateFingerprint = "3q2-7wE2bVv7oPqkS0wq7m9m6k1a8yM4f9c0Zr2xYhE",
        name = "nas",
        local = listOf("192.168.1.10:8443"),
        remote = listOf("203.0.113.7:8443"),
        username = "monitee",
        password = "Xk9\$vT2qLm8!zR4wPa7"
    )

    @Test
    fun `builds the uri the app expects`() {
        // When
        val uri = payload.toUri()

        // Then
        uri shouldBe "monitee://pair?v=1&id=4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13&fp=3q2-7wE2bVv7oPqkS0wq7m9m6k1a8yM4f9c0Zr2xYhE&n=nas&l=192.168.1.10:8443&r=203.0.113.7:8443&u=monitee&p=Xk9%24vT2qLm8%21zR4wPa7"
    }

    @Test
    fun `leaves out the fingerprint, the name and remote endpoints when there are none`() {
        // Given
        val plain = payload.copy(certificateFingerprint = null, name = " ", remote = emptyList(), local = listOf("http://10.0.0.2:8080"))

        // When
        val uri = plain.toUri()

        // Then
        uri shouldBe "monitee://pair?v=1&id=4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13&l=http://10.0.0.2:8080&u=monitee&p=Xk9%24vT2qLm8%21zR4wPa7"
    }

    @Test
    fun `repeats the key for every endpoint in order`() {
        // Given
        val several = payload.copy(local = listOf("10.0.0.2:8443", "[fd00::5]:8443"), remote = listOf("a.example:8443", "b.example:443"))

        // When
        val uri = several.toUri()

        // Then
        uri shouldBe "monitee://pair?v=1&id=4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13&fp=3q2-7wE2bVv7oPqkS0wq7m9m6k1a8yM4f9c0Zr2xYhE&n=nas&l=10.0.0.2:8443&l=%5Bfd00::5%5D:8443&r=a.example:8443&r=b.example:443&u=monitee&p=Xk9%24vT2qLm8%21zR4wPa7"
    }

    @Test
    fun `shortens the name to 32 characters`() {
        // Given
        val long = payload.copy(name = "a".repeat(40))

        // When
        val uri = long.toUri()

        // Then
        uri shouldNotContain "a".repeat(33)
    }

    @ParameterizedTest
    @CsvSource(
        "'a+b', a%2Bb",
        "'a b', a%20b",
        "'a&b=c', a%26b%3Dc",
        "'50%', 50%25",
        "'å', %C3%A5",
        "'a;b#c?', a%3Bb%23c%3F",
        "'Az09-._~:/', Az09-._~:/",
    )
    fun `percent encodes everything that would break the query`(value: String, encoded: String) {
        // When
        val result = PairingPayload.percentEncode(value)

        // Then
        result shouldBe encoded
    }

    @Test
    fun `drops trailing local endpoints until the uri fits`() {
        // Given
        val crowded = payload.copy(local = listOf("192.168.1.10:8443", "10.0.0.2:8443", "100.64.0.9:8443", "172.20.0.4:8443"))
        val limit = payload.copy(local = listOf("192.168.1.10:8443", "10.0.0.2:8443")).toUri().length

        // When
        val fitted = crowded.fitting(limit)

        // Then
        fitted.local shouldBe listOf("192.168.1.10:8443", "10.0.0.2:8443")
    }

    @Test
    fun `keeps the first local endpoint even when the uri is still too long`() {
        // Given
        val crowded = payload.copy(local = listOf("192.168.1.10:8443", "10.0.0.2:8443"))

        // When
        val fitted = crowded.fitting(10)

        // Then
        fitted.local shouldBe listOf("192.168.1.10:8443")
    }
}
