package com.krillsson.sysapi.softwareupdates.unraid

import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateCheck
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test

class UnraidOperatingSystemUpdateSourceTest {

    private val unraidHost = mockk<UnraidHost> {
        every { isUnraid() } returns true
        every { osVersion() } returns "7.1.4"
    }
    private val client = mockk<UnraidUpdateClient> {
        every { latestRelease("7.1.4") } returns Result.success(
            UnraidRelease("7.4.1", isNewer = true, releaseNotesUrl = "https://docs.unraid.net/7.4.1")
        )
    }
    private val source = UnraidOperatingSystemUpdateSource(unraidHost, client)

    @Test
    fun `reports the latest unraid release for the installed version`() {
        // When
        val check = source.check()

        // Then
        check shouldBe OperatingSystemUpdateCheck.Found(
            "7.1.4", "7.4.1", isUpdateAvailable = true, releaseNotesUrl = "https://docs.unraid.net/7.4.1"
        )
    }

    @Test
    fun `fails without asking releases_unraid_net when the installed version is unknown`() {
        // Given
        every { unraidHost.osVersion() } returns null

        // When
        val check = source.check()

        // Then
        check shouldBe OperatingSystemUpdateCheck.Failed(UnraidOperatingSystemUpdateSource.UNKNOWN_VERSION_REASON)
        verify(exactly = 0) { client.latestRelease(any()) }
    }

    @Test
    fun `fails with the reason releases_unraid_net could not be reached`() {
        // Given
        every { client.latestRelease("7.1.4") } returns Result.failure(IllegalStateException("timeout"))

        // When
        val check = source.check()

        // Then
        check shouldBe OperatingSystemUpdateCheck.Failed("Could not reach releases.unraid.net: timeout")
    }

    @Test
    fun `is supported only on unraid`() {
        // Given
        every { unraidHost.isUnraid() } returns false

        // When
        val supported = source.isSupported()

        // Then
        supported shouldBe false
    }
}
