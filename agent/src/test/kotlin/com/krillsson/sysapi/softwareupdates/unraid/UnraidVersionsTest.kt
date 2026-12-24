package com.krillsson.sysapi.softwareupdates.unraid

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class UnraidVersionsTest {

    @Test
    fun `reads the unraid version from var ini`() {
        // Given
        val lines = listOf("""NAME="Tower"""", """timeZone="Europe/Stockholm"""", """version="7.1.4"""", """versionX="x"""")

        // When
        val version = UnraidVersions.fromVarIni(lines)

        // Then
        version shouldBe "7.1.4"
    }

    @ParameterizedTest
    @CsvSource(
        "6.11.0, 7.1.4, -1",
        "7.1.4, 7.1.4, 0",
        "7.2.0, 7.1.10, 1",
        "7.1.10, 7.1.9, 1",
        "7.0, 7.0.0, 0",
        "7.2.0-beta.2, 7.2.0-beta.10, -1"
    )
    fun `compares versions part by part`(left: String, right: String, expected: Int) {
        // When
        val comparison = UnraidVersions.compare(left, right)

        // Then
        Integer.signum(comparison) shouldBe expected
    }

    @ParameterizedTest
    @CsvSource(
        "2025.02.14, 2024.12.01, true",
        "2025.02.14, 2025.02.14, false",
        "2025.02.14a, 2025.02.14, true",
        "2024.12.01, 2025.02.14, false"
    )
    fun `treats a plugin version as newer the way unraid compares them`(available: String, installed: String, expected: Boolean) {
        // When
        val newer = UnraidVersions.isPluginNewer(available, installed)

        // Then
        newer shouldBe expected
    }
}
