package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.config.SoftwareUpdatesConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.monitoring.MutableClock
import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import com.krillsson.sysapi.softwareupdates.unraid.UnraidHost
import com.krillsson.sysapi.softwareupdates.unraid.UnraidRelease
import com.krillsson.sysapi.softwareupdates.unraid.UnraidUpdateClient
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.time.Duration

class OperatingSystemUpdateServiceTest {

    private val clock = MutableClock()
    private val unraidHost = mockk<UnraidHost> {
        every { isUnraid() } returns true
        every { osVersion() } returns "7.1.4"
    }
    private val client = mockk<UnraidUpdateClient> {
        every { latestRelease("7.1.4") } returns Result.success(UnraidRelease("7.4.1", isNewer = true, releaseNotesUrl = null))
    }

    private fun service(config: SoftwareUpdatesConfiguration = SoftwareUpdatesConfiguration()) = OperatingSystemUpdateService(
        unraidHost,
        client,
        clock,
        mockk<YAMLConfigFile> { every { softwareUpdates } returns config }
    )

    @Test
    fun `reports a newer unraid release`() {
        // When
        val status = service().status()

        // Then
        status shouldBe OperatingSystemUpdateService.Status.Checked(
            OperatingSystemUpdate("7.1.4", "7.4.1", isUpdateAvailable = true, releaseNotesUrl = null, checkedAt = START_OF_TIME)
        )
    }

    @Test
    fun `reports unsupported on anything but unraid`() {
        // Given
        every { unraidHost.isUnraid() } returns false

        // When
        val status = service().status()

        // Then
        status shouldBe OperatingSystemUpdateService.Status.Unavailable(OperatingSystemUpdateService.UNSUPPORTED_REASON, isDisabled = false)
        verify(exactly = 0) { client.latestRelease(any()) }
    }

    @Test
    fun `checks again only once the check interval has passed`() {
        // Given
        val service = service()
        service.status()

        // When
        clock.advance(Duration.ofHours(23))
        service.refreshWhenDue()
        clock.advance(Duration.ofHours(1))
        service.refreshWhenDue()

        // Then
        verify(exactly = 2) { client.latestRelease("7.1.4") }
    }

    @Test
    fun `retries within the hour after releases_unraid_net could not be reached`() {
        // Given
        every { client.latestRelease("7.1.4") } returnsMany listOf(
            Result.failure(IllegalStateException("timeout")),
            Result.success(UnraidRelease("7.1.4", isNewer = false, releaseNotesUrl = null))
        )
        val service = service()
        val failed = service.status()

        // When
        clock.advance(Duration.ofHours(1))
        service.refreshWhenDue()

        // Then
        failed.shouldBeInstanceOf<OperatingSystemUpdateService.Status.Unavailable>().reason shouldBe
            "Could not reach releases.unraid.net: timeout"
        service.checkedUpdate()?.isUpdateAvailable shouldBe false
    }
}
