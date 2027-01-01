package com.krillsson.sysapi.docker

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.module.SimpleModule
import com.github.dockerjava.api.model.Capability
import com.github.dockerjava.api.model.HostConfig
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class CapabilityDeserializerTest {

    private val mapper = ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        .configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true)
        .registerModule(SimpleModule().addDeserializer(Capability::class.java, CapabilityDeserializer()))

    private fun hostConfig(json: String): HostConfig = mapper.readValue(json, HostConfig::class.java)

    @ParameterizedTest
    @CsvSource(
        "CAP_CHOWN, CHOWN",
        "CHOWN, CHOWN",
        "CAP_NET_BIND_SERVICE, NET_BIND_SERVICE",
        "ALL, ALL"
    )
    fun `reads a capability with or without the kernel prefix`(reported: String, expected: Capability) {
        // Given
        val json = """{"CapAdd": ["$reported"]}"""

        // When
        val config = hostConfig(json)

        // Then
        config.capAdd!!.toList() shouldBe listOf(expected)
    }

    @Test
    fun `reads the capabilities of a container that adds some after dropping all`() {
        // Given
        val json = """{"CapAdd": ["CAP_CHOWN", "CAP_DAC_OVERRIDE", "CAP_SETGID", "CAP_SETUID"], "CapDrop": ["ALL"]}"""

        // When
        val config = hostConfig(json)

        // Then
        config.capAdd!!.toList() shouldBe listOf(
            Capability.CHOWN,
            Capability.DAC_OVERRIDE,
            Capability.SETGID,
            Capability.SETUID
        )
        config.capDrop!!.toList() shouldBe listOf(Capability.ALL)
    }

    @Test
    fun `writes a capability it read with the kernel prefix back without it`() {
        // Given
        val config = hostConfig("""{"CapAdd": ["CAP_CHOWN"]}""")

        // When
        val json = mapper.writeValueAsString(config.capAdd)

        // Then
        json shouldBe """["CHOWN"]"""
    }

    @Test
    fun `reads a capability docker-java does not know as null`() {
        // Given
        val json = """{"CapAdd": ["CAP_SOMETHING_NEW"]}"""

        // When
        val config = hostConfig(json)

        // Then
        config.capAdd!!.toList() shouldBe listOf(null)
    }
}
