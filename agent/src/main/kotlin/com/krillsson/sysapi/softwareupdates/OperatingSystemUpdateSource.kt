package com.krillsson.sysapi.softwareupdates

interface OperatingSystemUpdateSource {
    fun isSupported(): Boolean

    fun check(): OperatingSystemUpdateCheck
}

sealed interface OperatingSystemUpdateCheck {
    data class Found(
        val installedVersion: String,
        val latestVersion: String,
        val isUpdateAvailable: Boolean,
        val releaseNotesUrl: String?
    ) : OperatingSystemUpdateCheck

    data class Failed(val reason: String) : OperatingSystemUpdateCheck
}
