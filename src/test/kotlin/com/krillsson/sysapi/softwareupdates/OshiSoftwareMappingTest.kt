package com.krillsson.sysapi.softwareupdates

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import oshi.software.os.ApplicationInfo
import oshi.software.os.AvailableUpdates
import java.time.Instant

class OshiSoftwareMappingTest {

    private fun oshiUpdate(
        classification: oshi.software.os.SoftwareUpdate.Classification = oshi.software.os.SoftwareUpdate.Classification.SECURITY,
        additionalInfo: Map<String, String> = mapOf("architecture" to "amd64", "repository" to "Debian-Security:12/stable-security")
    ) = oshi.software.os.SoftwareUpdate("openssl", "3.0.15-1~deb12u1", "3.0.17-1~deb12u2", classification, additionalInfo)

    @Test
    fun `maps what dpkg reports for an installed package`() {
        // Given
        val info = ApplicationInfo(
            "openssl", "3.0.15-1~deb12u1", "Debian OpenSSL Team", 1_733_000_000_000L,
            mapOf("architecture" to "amd64", "source" to "unknown")
        )

        // When
        val application = info.asInstalledApplication()

        // Then
        application shouldBe InstalledApplication(
            name = "openssl",
            version = "3.0.15-1~deb12u1",
            vendor = "Debian OpenSSL Team",
            architecture = "amd64",
            installedAt = Instant.ofEpochMilli(1_733_000_000_000L)
        )
    }

    @Test
    fun `reads unknown and empty values from oshi as missing`() {
        // Given
        val info = ApplicationInfo("Safari", "unknown", "", 0L, mapOf("architecture" to "unknown"))

        // When
        val application = info.asInstalledApplication()

        // Then
        application shouldBe InstalledApplication("Safari", null, null, null, null)
    }

    @ParameterizedTest
    @CsvSource(
        "SECURITY, SECURITY",
        "OTHER, OTHER",
        "UNKNOWN, UNKNOWN"
    )
    fun `keeps the package manager's classification of an update`(
        classification: oshi.software.os.SoftwareUpdate.Classification,
        expected: UpdateClassification
    ) {
        // Given
        val updates = AvailableUpdates(1L, listOf(oshiUpdate(classification)))

        // When
        val pending = updates.asPendingUpdates()

        // Then
        (pending as PendingUpdates.Listed).updates.single().classification shouldBe expected
    }

    @Test
    fun `maps an update with its architecture and repository`() {
        // Given
        val updates = AvailableUpdates(1_765_000_000_000L, listOf(oshiUpdate()))

        // When
        val pending = updates.asPendingUpdates()

        // Then
        pending shouldBe PendingUpdates.Listed(
            listOf(
                SoftwareUpdate(
                    name = "openssl",
                    architecture = "amd64",
                    installedVersion = "3.0.15-1~deb12u1",
                    availableVersion = "3.0.17-1~deb12u2",
                    classification = UpdateClassification.SECURITY,
                    repository = "Debian-Security:12/stable-security"
                )
            ),
            Instant.ofEpochMilli(1_765_000_000_000L)
        )
    }

    @Test
    fun `reports no updates without a recorded check as unlisted rather than up to date`() {
        // Given
        val updates = AvailableUpdates.NONE

        // When
        val pending = updates.asPendingUpdates()

        // Then
        pending shouldBe PendingUpdates.Unlisted(NEVER_CHECKED_REASON)
    }

    @Test
    fun `lists updates even when the package manager does not record when it last checked`() {
        // Given
        val updates = AvailableUpdates(0L, listOf(oshiUpdate()))

        // When
        val pending = updates.asPendingUpdates()

        // Then
        pending.shouldBeInstanceOf<PendingUpdates.Listed>().lastChecked shouldBe null
    }

    @Test
    fun `reports no updates after a recorded check as up to date`() {
        // Given
        val updates = AvailableUpdates(1_765_000_000_000L, emptyList())

        // When
        val pending = updates.asPendingUpdates()

        // Then
        pending shouldBe PendingUpdates.Listed(emptyList(), Instant.ofEpochMilli(1_765_000_000_000L))
    }
}
