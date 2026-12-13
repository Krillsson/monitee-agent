package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.Threads
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.domain.system.Platform
import com.krillsson.sysapi.docker.SelfContainer
import com.krillsson.sysapi.softwareupdates.unraid.UnraidHost
import com.krillsson.sysapi.softwareupdates.unraid.UnraidPluginSoftware
import com.krillsson.sysapi.util.logger
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import oshi.software.os.OperatingSystem
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeUnit

@Service
class InstalledSoftwareService(
    private val operatingSystem: OperatingSystem,
    private val platform: Platform,
    private val selfContainer: SelfContainer,
    private val unraidHost: UnraidHost,
    private val unraidPluginSoftware: UnraidPluginSoftware,
    private val clock: Clock,
    yamlConfigFile: YAMLConfigFile
) {
    sealed interface Status {
        data class Available(val software: InstalledSoftware) : Status
        data class Unavailable(val reason: String, val isDisabled: Boolean) : Status
    }

    companion object {
        const val DISABLED_REASON =
            "Listing installed software is currently disabled. You can change this in the configuration.yml"
        const val CONTAINER_REASON =
            "Installed software can't be listed while the agent runs in a container, since it would list the container's packages instead of the host's"
        const val UNRAID_PLUGINS_NOT_MOUNTED_REASON =
            "Mount /boot/config/plugins read-only into the container to list the Unraid plugins"
    }

    private val logger by logger()

    private val config = yamlConfigFile.softwareUpdates
    private val interval = Duration.ofHours(config.checkIntervalHours)

    @Volatile
    private var latest: InstalledSoftware? = null

    fun status(): Status = when {
        !config.enabled -> Status.Unavailable(DISABLED_REASON, isDisabled = true)
        unraidHost.isUnraid() && !unraidHost.canReadPlugins() -> Status.Unavailable(UNRAID_PLUGINS_NOT_MOUNTED_REASON, isDisabled = false)
        unraidHost.isUnraid() -> Status.Available(latest ?: refresh())
        selfContainer.isInContainer() -> Status.Unavailable(CONTAINER_REASON, isDisabled = false)
        else -> Status.Available(latest ?: refresh())
    }

    fun listedUpdates(): PendingUpdates.Listed? =
        ((status() as? Status.Available)?.software?.pendingUpdates as? PendingUpdates.Listed)

    @Scheduled(initialDelay = 1, fixedRate = 60, timeUnit = TimeUnit.MINUTES, scheduler = Threads.IO_SCHEDULER)
    fun refreshWhenDue() {
        if (status() is Status.Available) {
            refresh()
        }
    }

    @Synchronized
    fun refresh(): InstalledSoftware {
        val current = latest
        val result = when {
            current != null && current.checkedAt.plus(interval).isAfter(clock.instant()) -> current
            unraidHost.isUnraid() -> unraidPluginSoftware.read(clock.instant())
            else -> read()
        }
        latest = result
        return result
    }

    private fun read(): InstalledSoftware {
        val applications = operatingSystem.installedApplications.map { it.asInstalledApplication() }
        val pendingUpdates = when (platform) {
            Platform.MACOS -> PendingUpdates.Unlisted("Listing available updates is not supported on macOS")
            Platform.WINDOWS -> PendingUpdates.Unlisted("Listing available updates is not supported on Windows")
            else -> operatingSystem.availableUpdates.asPendingUpdates()
        }
        logger.info(
            "Read {} installed applications and {}",
            applications.size,
            (pendingUpdates as? PendingUpdates.Listed)?.let { "${it.updates.size} available updates (${it.securityCount} security)" }
                ?: "no updates"
        )
        return InstalledSoftware(applications, pendingUpdates, clock.instant())
    }
}
