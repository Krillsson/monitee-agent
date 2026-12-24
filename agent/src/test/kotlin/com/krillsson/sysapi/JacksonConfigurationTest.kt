package com.krillsson.sysapi

import com.fasterxml.jackson.module.kotlin.readValue
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.Optional

class JacksonConfigurationTest {

    private val mapper = JacksonConfiguration.applicationObjectMapper()

    enum class Kind { CPU_LOAD, MEMORY_USED }

    data class Stored(
        val kind: Kind,
        val createdAt: Instant,
        val interval: Duration,
        val note: String?
    )

    data class WithOptional(val value: Optional<String>)

    @Test
    fun `writes dates and durations as ISO strings`() {
        // Given
        val stored = Stored(Kind.CPU_LOAD, Instant.parse("2026-12-20T10:15:30Z"), Duration.ofMinutes(5), null)

        // When
        val json = mapper.writeValueAsString(stored)

        // Then
        json shouldBe """{"kind":"CPU_LOAD","createdAt":"2026-12-20T10:15:30Z","interval":"PT5M","note":null}"""
    }

    @Test
    fun `reads a stored value with unknown keys, lowercase enums and epoch dates`() {
        // Given
        val json = """{"Kind":"memory_used","createdAt":1797761730.000000000,"interval":"PT5M","removedLater":true}"""

        // When
        val stored = mapper.readValue<Stored>(json)

        // Then
        stored shouldBe Stored(Kind.MEMORY_USED, Instant.parse("2026-12-20T10:15:30Z"), Duration.ofMinutes(5), null)
    }

    @Test
    fun `writes an Optional as its value`() {
        // When
        val json = mapper.writeValueAsString(WithOptional(Optional.of("a")))

        // Then
        json shouldBe """{"value":"a"}"""
    }
}
