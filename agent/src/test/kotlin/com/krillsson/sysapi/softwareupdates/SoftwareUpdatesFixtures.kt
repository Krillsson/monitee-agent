package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import java.time.Instant

fun installedApplication(
    name: String = "openssl",
    architecture: String? = "amd64",
    version: String? = "3.0.15-1~deb12u1"
) = InstalledApplication(name, version, vendor = null, architecture = architecture, installedAt = null)

fun softwareUpdate(
    name: String = "openssl",
    architecture: String? = "amd64",
    classification: UpdateClassification = UpdateClassification.SECURITY
) = SoftwareUpdate(
    name = name,
    architecture = architecture,
    installedVersion = "3.0.15-1~deb12u1",
    availableVersion = "3.0.17-1~deb12u2",
    classification = classification,
    repository = "Debian-Security:12/stable-security"
)

fun listedUpdates(
    vararg updates: SoftwareUpdate,
    lastChecked: Instant? = START_OF_TIME
) = PendingUpdates.Listed(updates.toList(), lastChecked)

fun installedSoftware(
    applications: List<InstalledApplication>,
    updates: List<SoftwareUpdate>
) = InstalledSoftware(applications, PendingUpdates.Listed(updates, START_OF_TIME), START_OF_TIME)
