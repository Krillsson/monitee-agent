package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.Threads
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.softwareupdates.unraid.UnraidHost
import com.krillsson.sysapi.softwareupdates.unraid.UnraidRelease
import com.krillsson.sysapi.softwareupdates.unraid.UnraidUpdateClient
import com.krillsson.sysapi.util.logger
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

data class OperatingSystemUpdate(
    val installedVersion: String,
    val latestVersion: String,
    val isUpdateAvailable: Boolean,
    val releaseNotesUrl: String?,
    val checkedAt: Instant
)

@Service
class OperatingSystemUpdateService(
    private val unraidHost: UnraidHost,
    private val client: UnraidUpdateClient,
    private val clock: Clock,
    yamlConfigFile: YAMLConfigFile
) {
    sealed interface Status {
        data class Checked(val update: OperatingSystemUpdate) : Status
        data class Unavailable(val reason: String, val isDisabled: Boolean) : Status
    }

    companion object {
        const val DISABLED_REASON =
            "Checking for operating system updates is currently disabled. You can change this in the configuration.yml"
        const val UNSUPPORTED_REASON = "Operating system updates are only checked on Unraid"
        const val UNKNOWN_VERSION_REASON = "The installed Unraid version could not be read from /var/local/emhttp/var.ini"
        private val RETRY_INTERVAL_AFTER_ERROR: Duration = Duration.ofHours(1)
    }

    private data class Result(val status: Status, val nextCheck: Instant)

    private val logger by logger()

    private val config = yamlConfigFile.softwareUpdates
    private val interval = Duration.ofHours(config.checkIntervalHours)

    @Volatile
    private var latest: Result? = null

    fun status(): Status = when {
        !config.enabled -> Status.Unavailable(DISABLED_REASON, isDisabled = true)
        !unraidHost.isUnraid() -> Status.Unavailable(UNSUPPORTED_REASON, isDisabled = false)
        else -> (latest ?: refresh()).status
    }

    fun checkedUpdate(): OperatingSystemUpdate? = (status() as? Status.Checked)?.update

    @Scheduled(initialDelay = 1, fixedRate = 60, timeUnit = TimeUnit.MINUTES, scheduler = Threads.IO_SCHEDULER)
    fun refreshWhenDue() {
        if (config.enabled && unraidHost.isUnraid()) {
            refresh()
        }
    }

    @Synchronized
    private fun refresh(): Result {
        val current = latest
        return when {
            current != null && current.nextCheck.isAfter(clock.instant()) -> current
            else -> check().also { latest = it }
        }
    }

    private fun check(): Result {
        val now = clock.instant()
        return when (val installedVersion = unraidHost.osVersion()) {
            null -> unavailable(UNKNOWN_VERSION_REASON, now)
            else -> client.latestRelease(installedVersion).fold(
                onSuccess = { checked(installedVersion, it, now) },
                onFailure = { unavailable("Could not reach releases.unraid.net: ${it.message}", now) }
            )
        }
    }

    private fun checked(installedVersion: String, release: UnraidRelease, now: Instant): Result {
        logger.info("Unraid {} is installed, {} is the latest release", installedVersion, release.version)
        val update = OperatingSystemUpdate(
            installedVersion = installedVersion,
            latestVersion = release.version,
            isUpdateAvailable = release.isNewer,
            releaseNotesUrl = release.releaseNotesUrl,
            checkedAt = now
        )
        return Result(Status.Checked(update), now.plus(interval))
    }

    private fun unavailable(reason: String, now: Instant): Result {
        logger.warn("Operating system update check failed: {}", reason)
        return Result(Status.Unavailable(reason, isDisabled = false), now.plus(RETRY_INTERVAL_AFTER_ERROR))
    }
}
