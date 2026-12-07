package com.krillsson.sysapi.softwareupdates

import java.time.Instant

data class InstalledApplication(
    val name: String,
    val version: String?,
    val vendor: String?,
    val architecture: String?,
    val installedAt: Instant?
)

enum class UpdateClassification {
    SECURITY,
    OTHER,
    UNKNOWN
}

data class SoftwareUpdate(
    val name: String,
    val architecture: String?,
    val installedVersion: String?,
    val availableVersion: String?,
    val classification: UpdateClassification,
    val repository: String?
)

sealed interface PendingUpdates {
    data class Listed(
        val updates: List<SoftwareUpdate>,
        val lastChecked: Instant?
    ) : PendingUpdates {
        val securityCount: Int = updates.count { it.classification == UpdateClassification.SECURITY }
    }

    data class Unlisted(val reason: String) : PendingUpdates
}

class InstalledSoftware(
    val applications: List<InstalledApplication>,
    val pendingUpdates: PendingUpdates,
    val checkedAt: Instant
) {
    private val updates = (pendingUpdates as? PendingUpdates.Listed)?.updates.orEmpty()
    private val applicationLookup = NameAndArchitectureLookup(applications, { it.name }, { it.architecture })
    private val updateLookup = NameAndArchitectureLookup(updates, { it.name }, { it.architecture })

    fun updateFor(application: InstalledApplication): SoftwareUpdate? =
        updateLookup.find(application.name, application.architecture)

    fun applicationFor(update: SoftwareUpdate): InstalledApplication? =
        applicationLookup.find(update.name, update.architecture)
}

private class NameAndArchitectureLookup<T>(
    items: List<T>,
    name: (T) -> String,
    private val architecture: (T) -> String?
) {
    private val byNameAndArchitecture = items.associateBy { name(it) to architecture(it) }
    private val byName = items.groupBy(name)

    fun find(name: String, architecture: String?): T? {
        val exact = byNameAndArchitecture[name to architecture]
        val onlyOneByName = byName[name]?.singleOrNull()
        return when {
            exact != null -> exact
            onlyOneByName != null && (architecture == null || architecture(onlyOneByName) == null) -> onlyOneByName
            else -> null
        }
    }
}
