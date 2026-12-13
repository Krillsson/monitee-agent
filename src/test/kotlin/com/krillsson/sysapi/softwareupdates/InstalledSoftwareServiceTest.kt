package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.config.SoftwareUpdatesConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.domain.system.Platform
import com.krillsson.sysapi.docker.SelfContainer
import com.krillsson.sysapi.core.monitoring.MutableClock
import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import com.krillsson.sysapi.softwareupdates.unraid.UnraidHost
import com.krillsson.sysapi.softwareupdates.unraid.UnraidPluginSoftware
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import oshi.software.os.ApplicationInfo
import oshi.software.os.AvailableUpdates
import oshi.software.os.OperatingSystem
import java.time.Duration

class InstalledSoftwareServiceTest {

    private val clock = MutableClock()
    private val selfContainer = mockk<SelfContainer> { every { isInContainer() } returns false }
    private val unraidHost = mockk<UnraidHost> {
        every { isUnraid() } returns false
        every { canReadPlugins() } returns true
    }
    private val unraidPluginSoftware = mockk<UnraidPluginSoftware>()
    private val operatingSystem = mockk<OperatingSystem> {
        every { installedApplications } returns listOf(ApplicationInfo("openssl", "3.0.15", "Debian", 0L, mapOf("architecture" to "amd64")))
        every { availableUpdates } returns AvailableUpdates(
            1L,
            listOf(
                oshi.software.os.SoftwareUpdate(
                    "openssl", "3.0.15", "3.0.17",
                    oshi.software.os.SoftwareUpdate.Classification.SECURITY,
                    mapOf("architecture" to "amd64")
                )
            )
        )
    }

    private fun service(
        platform: Platform = Platform.LINUX,
        config: SoftwareUpdatesConfiguration = SoftwareUpdatesConfiguration()
    ) = InstalledSoftwareService(
        operatingSystem,
        platform,
        selfContainer,
        unraidHost,
        unraidPluginSoftware,
        clock,
        mockk<YAMLConfigFile> { every { softwareUpdates } returns config }
    )

    @Test
    fun `lists the installed applications and the updates linked to them`() {
        // When
        val status = service().status()

        // Then
        val software = status.shouldBeInstanceOf<InstalledSoftwareService.Status.Available>().software
        val application = software.applications.single()
        software.updateFor(application)?.availableVersion shouldBe "3.0.17"
        software.pendingUpdates.shouldBeInstanceOf<PendingUpdates.Listed>().securityCount shouldBe 1
    }

    @Test
    fun `reports disabled without reading anything`() {
        // When
        val status = service(config = SoftwareUpdatesConfiguration(enabled = false)).status()

        // Then
        status shouldBe InstalledSoftwareService.Status.Unavailable(InstalledSoftwareService.DISABLED_REASON, isDisabled = true)
        verify(exactly = 0) { operatingSystem.installedApplications }
    }

    @Test
    fun `does not read the container's own packages as the host's`() {
        // Given
        every { selfContainer.isInContainer() } returns true
        val service = service()

        // When
        val status = service.status()
        service.refreshWhenDue()

        // Then
        status shouldBe InstalledSoftwareService.Status.Unavailable(InstalledSoftwareService.CONTAINER_REASON, isDisabled = false)
        verify(exactly = 0) { operatingSystem.installedApplications }
    }

    @ParameterizedTest
    @CsvSource(
        "MACOS, Listing available updates is not supported on macOS",
        "WINDOWS, Listing available updates is not supported on Windows"
    )
    fun `lists installed applications but no updates where oshi has none`(platform: Platform, reason: String) {
        // When
        val status = service(platform).status()

        // Then
        val software = status.shouldBeInstanceOf<InstalledSoftwareService.Status.Available>().software
        software.applications.size shouldBe 1
        software.pendingUpdates shouldBe PendingUpdates.Unlisted(reason)
        verify(exactly = 0) { operatingSystem.availableUpdates }
    }

    @Test
    fun `keeps what it read until the check interval has passed`() {
        // Given
        val service = service(config = SoftwareUpdatesConfiguration(checkIntervalHours = 24))
        service.status()

        // When
        clock.advance(Duration.ofHours(23))
        service.refreshWhenDue()

        // Then
        verify(exactly = 1) { operatingSystem.installedApplications }
    }

    @Test
    fun `reads the host again once the check interval has passed`() {
        // Given
        val service = service(config = SoftwareUpdatesConfiguration(checkIntervalHours = 24))
        service.status()

        // When
        clock.advance(Duration.ofHours(24))
        service.refreshWhenDue()

        // Then
        verify(exactly = 2) { operatingSystem.installedApplications }
    }

    @Test
    fun `lists the unraid plugins instead of the container's packages`() {
        // Given
        every { selfContainer.isInContainer() } returns true
        every { unraidHost.isUnraid() } returns true
        val plugins = installedSoftware(listOf(installedApplication("unassigned.devices", null)), emptyList())
        every { unraidPluginSoftware.read(START_OF_TIME) } returns plugins

        // When
        val status = service().status()

        // Then
        status shouldBe InstalledSoftwareService.Status.Available(plugins)
        verify(exactly = 0) { operatingSystem.installedApplications }
    }

    @Test
    fun `asks for the plugins mount on unraid without it`() {
        // Given
        every { unraidHost.isUnraid() } returns true
        every { unraidHost.canReadPlugins() } returns false

        // When
        val status = service().status()

        // Then
        status shouldBe InstalledSoftwareService.Status.Unavailable(
            InstalledSoftwareService.UNRAID_PLUGINS_NOT_MOUNTED_REASON,
            isDisabled = false
        )
    }
}
