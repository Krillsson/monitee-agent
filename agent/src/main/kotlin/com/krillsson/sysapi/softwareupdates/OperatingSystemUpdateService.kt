package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.Threads
import com.krillsson.sysapi.config.YAMLConfigFile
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
    private val sources: List<OperatingSystemUpdateSource>,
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
        const val UNSUPPORTED_REASON = "Operating system updates are not checked on this platform"
        private val RETRY_INTERVAL_AFTER_ERROR: Duration = Duration.ofHours(1)
    }

    private data class Result(val status: Status, val nextCheck: Instant)

    private val logger by logger()

    private val config = yamlConfigFile.softwareUpdates
    private val interval = Duration.ofHours(config.checkIntervalHours)

    @Volatile
    private var latest: Result? = null

    fun status(): Status {
        val source = supportedSource()
        return when {
            !config.enabled -> Status.Unavailable(DISABLED_REASON, isDisabled = true)
            source == null -> Status.Unavailable(UNSUPPORTED_REASON, isDisabled = false)
            else -> (latest ?: refresh(source)).status
        }
    }

    fun checkedUpdate(): OperatingSystemUpdate? = (status() as? Status.Checked)?.update

    @Scheduled(initialDelay = 1, fixedRate = 60, timeUnit = TimeUnit.MINUTES, scheduler = Threads.IO_SCHEDULER)
    fun refreshWhenDue() {
        val source = supportedSource()
        if (config.enabled && source != null) {
            refresh(source)
        }
    }

    private fun supportedSource(): OperatingSystemUpdateSource? = sources.firstOrNull { it.isSupported() }

    @Synchronized
    private fun refresh(source: OperatingSystemUpdateSource): Result {
        val current = latest
        val result = when {
            current != null && current.nextCheck.isAfter(clock.instant()) -> current
            else -> check(source)
        }
        latest = result
        return result
    }

    private fun check(source: OperatingSystemUpdateSource): Result {
        val now = clock.instant()
        return when (val check = source.check()) {
            is OperatingSystemUpdateCheck.Found -> checked(check, now)
            is OperatingSystemUpdateCheck.Failed -> unavailable(check.reason, now)
        }
    }

    private fun checked(found: OperatingSystemUpdateCheck.Found, now: Instant): Result {
        logger.info("Operating system {} is installed, {} is the latest release", found.installedVersion, found.latestVersion)
        val update = OperatingSystemUpdate(
            installedVersion = found.installedVersion,
            latestVersion = found.latestVersion,
            isUpdateAvailable = found.isUpdateAvailable,
            releaseNotesUrl = found.releaseNotesUrl,
            checkedAt = now
        )
        return Result(Status.Checked(update), now.plus(interval))
    }

    private fun unavailable(reason: String, now: Instant): Result {
        logger.warn("Operating system update check failed: {}", reason)
        return Result(Status.Unavailable(reason, isDisabled = false), now.plus(RETRY_INTERVAL_AFTER_ERROR))
    }
}
