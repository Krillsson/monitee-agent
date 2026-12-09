package com.krillsson.sysapi.graphql.domain

import com.krillsson.sysapi.softwareupdates.InstalledApplication
import com.krillsson.sysapi.softwareupdates.InstalledSoftwareService
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateService
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.softwareupdates.SoftwareUpdate
import java.time.Instant

sealed interface InstalledApplicationsInfo
data class InstalledApplicationsAvailable(
    val applications: List<InstalledApplication>,
    val checkedAt: Instant
) : InstalledApplicationsInfo

data class InstalledApplicationsUnavailable(
    val reason: String,
    val isDisabled: Boolean
) : InstalledApplicationsInfo

sealed interface SoftwareUpdatesInfo
data class SoftwareUpdatesAvailable(
    val updates: List<SoftwareUpdate>,
    val securityCount: Int,
    val lastChecked: Instant?,
    val checkedAt: Instant
) : SoftwareUpdatesInfo

data class SoftwareUpdatesUnavailable(
    val reason: String,
    val isDisabled: Boolean
) : SoftwareUpdatesInfo

fun InstalledSoftwareService.Status.asInstalledApplicationsInfo(): InstalledApplicationsInfo = when (this) {
    is InstalledSoftwareService.Status.Available -> InstalledApplicationsAvailable(software.applications, software.checkedAt)
    is InstalledSoftwareService.Status.Unavailable -> InstalledApplicationsUnavailable(reason, isDisabled)
}

fun InstalledSoftwareService.Status.asSoftwareUpdatesInfo(): SoftwareUpdatesInfo = when (this) {
    is InstalledSoftwareService.Status.Available -> when (val pending = software.pendingUpdates) {
        is PendingUpdates.Listed -> SoftwareUpdatesAvailable(pending.updates, pending.securityCount, pending.lastChecked, software.checkedAt)
        is PendingUpdates.Unlisted -> SoftwareUpdatesUnavailable(pending.reason, isDisabled = false)
    }

    is InstalledSoftwareService.Status.Unavailable -> SoftwareUpdatesUnavailable(reason, isDisabled)
}

sealed interface OperatingSystemUpdateInfo
data class OperatingSystemUpdateChecked(
    val installedVersion: String,
    val latestVersion: String,
    val isUpdateAvailable: Boolean,
    val releaseNotesUrl: String?,
    val checkedAt: Instant
) : OperatingSystemUpdateInfo

data class OperatingSystemUpdateUnavailable(
    val reason: String,
    val isDisabled: Boolean
) : OperatingSystemUpdateInfo

fun OperatingSystemUpdateService.Status.asOperatingSystemUpdateInfo(): OperatingSystemUpdateInfo = when (this) {
    is OperatingSystemUpdateService.Status.Checked -> OperatingSystemUpdateChecked(
        update.installedVersion,
        update.latestVersion,
        update.isUpdateAvailable,
        update.releaseNotesUrl,
        update.checkedAt
    )

    is OperatingSystemUpdateService.Status.Unavailable -> OperatingSystemUpdateUnavailable(reason, isDisabled)
}
