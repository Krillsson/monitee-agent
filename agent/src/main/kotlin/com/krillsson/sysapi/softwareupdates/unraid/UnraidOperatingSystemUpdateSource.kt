package com.krillsson.sysapi.softwareupdates.unraid

import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateCheck
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateSource
import org.springframework.stereotype.Component

@Component
class UnraidOperatingSystemUpdateSource(
    private val unraidHost: UnraidHost,
    private val client: UnraidUpdateClient
) : OperatingSystemUpdateSource {

    companion object {
        const val UNKNOWN_VERSION_REASON = "The installed Unraid version could not be read from /var/local/emhttp/var.ini"
    }

    override fun isSupported(): Boolean = unraidHost.isUnraid()

    override fun check(): OperatingSystemUpdateCheck = when (val installedVersion = unraidHost.osVersion()) {
        null -> OperatingSystemUpdateCheck.Failed(UNKNOWN_VERSION_REASON)
        else -> client.latestRelease(installedVersion).fold(
            onSuccess = { found(installedVersion, it) },
            onFailure = { OperatingSystemUpdateCheck.Failed("Could not reach releases.unraid.net: ${it.message}") }
        )
    }

    private fun found(installedVersion: String, release: UnraidRelease) = OperatingSystemUpdateCheck.Found(
        installedVersion = installedVersion,
        latestVersion = release.version,
        isUpdateAvailable = release.isNewer,
        releaseNotesUrl = release.releaseNotesUrl
    )
}
