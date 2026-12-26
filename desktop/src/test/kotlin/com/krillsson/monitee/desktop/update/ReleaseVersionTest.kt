package com.krillsson.monitee.desktop.update

import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ReleaseVersionTest {

    @Test
    fun `reads a release tag`() {
        // When
        val version = ReleaseVersion.parse("0.53.1")

        // Then
        version shouldBe ReleaseVersion(0, 53, 1)
    }

    @ParameterizedTest
    @ValueSource(strings = ["v0.53.0", "0.53", "0.53.0-rc1", "0.53.0/../../x", "", "99999999999.0.0"])
    fun `refuses anything that is not a plain release tag`(text: String) {
        // When
        val version = ReleaseVersion.parse(text)

        // Then
        version shouldBe null
    }

    @Test
    fun `orders by number rather than by text`() {
        // When
        val newer = ReleaseVersion.parse("0.10.0")!!

        // Then
        newer shouldBeGreaterThan ReleaseVersion.parse("0.9.12")!!
    }

    @ParameterizedTest
    @CsvSource(
        "0.53.0, 0.52.0, 0.53.0",
        "0.52.0, 0.52.0, ",
        "0.51.0, 0.52.0, ",
        "v0.53.0, 0.52.0, ",
        ", 0.52.0, "
    )
    fun `offers only a release newer than this app`(availableUpdate: String?, current: String, expected: String?) {
        // When
        val offered = offeredUpdate(availableUpdate, ReleaseVersion.parse(current))

        // Then
        offered shouldBe expected?.let(ReleaseVersion::parse)
    }

    @Test
    fun `offers nothing when this app does not know its own version`() {
        // When
        val offered = offeredUpdate("0.53.0", null)

        // Then
        offered shouldBe null
    }

    @Test
    fun `knows the version it was built as`() {
        // When
        val version = ReleaseVersion.ofThisApp()

        // Then
        version shouldNotBe null
    }
}
