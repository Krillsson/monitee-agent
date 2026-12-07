package com.krillsson.sysapi.softwareupdates

import oshi.software.os.ApplicationInfo
import oshi.software.os.AvailableUpdates
import java.time.Instant

private const val ARCHITECTURE = "architecture"
private const val REPOSITORY = "repository"

const val NEVER_CHECKED_REASON =
    "The package manager has no record of checking for updates. Refresh its package index, with apt update for example"

fun ApplicationInfo.asInstalledApplication() = InstalledApplication(
    name = name,
    version = version.knownOrNull(),
    vendor = vendor.knownOrNull(),
    architecture = additionalInfo[ARCHITECTURE].knownOrNull(),
    installedAt = timestamp.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) }
)

fun AvailableUpdates.asPendingUpdates(): PendingUpdates = when {
    lastChecked == 0L && updates.isEmpty() -> PendingUpdates.Unlisted(NEVER_CHECKED_REASON)
    else -> PendingUpdates.Listed(
        updates = updates.map { it.asSoftwareUpdate() },
        lastChecked = lastChecked.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) }
    )
}

private fun oshi.software.os.SoftwareUpdate.asSoftwareUpdate() = SoftwareUpdate(
    name = name,
    architecture = additionalInfo[ARCHITECTURE].knownOrNull(),
    installedVersion = installedVersion.knownOrNull(),
    availableVersion = availableVersion.knownOrNull(),
    classification = when (classification) {
        oshi.software.os.SoftwareUpdate.Classification.SECURITY -> UpdateClassification.SECURITY
        oshi.software.os.SoftwareUpdate.Classification.OTHER -> UpdateClassification.OTHER
        else -> UpdateClassification.UNKNOWN
    },
    repository = additionalInfo[REPOSITORY].knownOrNull()
)

private fun String?.knownOrNull(): String? = this?.takeUnless { it.isBlank() || it.equals("unknown", ignoreCase = true) }
