package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.config.SoftwareUpdatesConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.monitoring.MutableClock
import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import java.time.Duration

class OperatingSystemUpdateServiceTest {

    private val clock = MutableClock()
    private val newerRelease = OperatingSystemUpdateCheck.Found("7.1.4", "7.4.1", isUpdateAvailable = true, releaseNotesUrl = null)
    private val source = mockk<OperatingSystemUpdateSource> {
        every { isSupported() } returns true
        every { check() } returns newerRelease
    }
    private val unsupportedSource = mockk<OperatingSystemUpdateSource> {
        every { isSupported() } returns false
    }

    private fun service(
        sources: List<OperatingSystemUpdateSource> = listOf(source),
        config: SoftwareUpdatesConfiguration = SoftwareUpdatesConfiguration()
    ) = OperatingSystemUpdateService(
        sources,
        clock,
        mockk<YAMLConfigFile> { every { softwareUpdates } returns config }
    )

    @Test
    fun `reports what the supported source found`() {
        // When
        val status = service(listOf(unsupportedSource, source)).status()

        // Then
        status shouldBe OperatingSystemUpdateService.Status.Checked(
            OperatingSystemUpdate("7.1.4", "7.4.1", isUpdateAvailable = true, releaseNotesUrl = null, checkedAt = START_OF_TIME)
        )
    }

    @Test
    fun `reports unsupported when no source supports the platform`() {
        // When
        val status = service(listOf(unsupportedSource)).status()

        // Then
        status shouldBe OperatingSystemUpdateService.Status.Unavailable(OperatingSystemUpdateService.UNSUPPORTED_REASON, isDisabled = false)
        verify(exactly = 0) { unsupportedSource.check() }
    }

    @Test
    fun `reports disabled without asking a source`() {
        // When
        val status = service(config = SoftwareUpdatesConfiguration(enabled = false)).status()

        // Then
        status shouldBe OperatingSystemUpdateService.Status.Unavailable(OperatingSystemUpdateService.DISABLED_REASON, isDisabled = true)
        verify(exactly = 0) { source.check() }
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
        verify(exactly = 2) { source.check() }
    }

    @Test
    fun `retries within the hour after a failed check`() {
        // Given
        every { source.check() } returnsMany listOf(
            OperatingSystemUpdateCheck.Failed("timeout"),
            OperatingSystemUpdateCheck.Found("7.1.4", "7.1.4", isUpdateAvailable = false, releaseNotesUrl = null)
        )
        val service = service()
        val failed = service.status()

        // When
        clock.advance(Duration.ofHours(1))
        service.refreshWhenDue()

        // Then
        failed.shouldBeInstanceOf<OperatingSystemUpdateService.Status.Unavailable>().reason shouldBe "timeout"
        service.checkedUpdate()?.isUpdateAvailable shouldBe false
    }
}
