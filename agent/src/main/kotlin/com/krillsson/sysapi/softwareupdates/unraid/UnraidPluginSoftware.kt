package com.krillsson.sysapi.softwareupdates.unraid

import com.krillsson.sysapi.softwareupdates.InstalledApplication
import com.krillsson.sysapi.softwareupdates.InstalledSoftware
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.softwareupdates.SoftwareUpdate
import com.krillsson.sysapi.softwareupdates.UpdateClassification
import com.krillsson.sysapi.util.logger
import org.springframework.stereotype.Component
import java.io.File
import java.time.Instant

@Component
class UnraidPluginSoftware(
    private val unraidHost: UnraidHost,
    private val client: UnraidUpdateClient
) {
    companion object {
        private val OPERATING_SYSTEM_PLUGINS = setOf("unRAIDServer", "unRAIDServer-")
        const val UNREACHABLE_REASON = "None of the plugins' update URLs could be reached"
    }

    private data class InstalledPlugin(val plugin: UnraidPlugin, val file: File)

    private val logger by logger()

    fun read(now: Instant): InstalledSoftware {
        val installed = installedPlugins()
        val osVersion = unraidHost.osVersion()
        val checked = installed.filter { it.plugin.version != null && it.plugin.pluginUrl != null }
            .map { it.plugin to latestVersionOf(it.plugin) }
        val updates = checked.mapNotNull { (plugin, latest) ->
            latest.getOrNull()?.takeIf { isUpdate(plugin, it, osVersion) }?.let { toUpdate(plugin, it) }
        }
        val pendingUpdates = when {
            checked.isNotEmpty() && checked.all { it.second.isFailure } -> PendingUpdates.Unlisted(UNREACHABLE_REASON)
            else -> PendingUpdates.Listed(updates, now)
        }
        return InstalledSoftware(installed.map { it.asInstalledApplication() }, pendingUpdates, now)
    }

    private fun installedPlugins(): List<InstalledPlugin> =
        unraidHost.pluginsDirectory.listFiles { file -> file.isFile && file.name.endsWith(".plg") }.orEmpty()
            .sortedBy { it.name }
            .mapNotNull { file ->
                UnraidPluginParser.parse(file.readText(), file.name.removeSuffix(".plg"))?.let { InstalledPlugin(it, file) }
            }
            .filterNot { it.plugin.name in OPERATING_SYSTEM_PLUGINS }

    private fun latestVersionOf(plugin: UnraidPlugin): Result<UnraidPlugin> =
        client.pluginFile(requireNotNull(plugin.pluginUrl))
            .mapCatching { requireNotNull(UnraidPluginParser.parse(it, plugin.name)) { "${plugin.pluginUrl} is not a plugin file" } }
            .onFailure { logger.warn("Could not check {} for an update: {}", plugin.name, it.message) }

    private fun isUpdate(installed: UnraidPlugin, latest: UnraidPlugin, osVersion: String?): Boolean {
        val latestVersion = latest.version
        val minimumOsVersion = latest.minimumOsVersion
        return latestVersion != null &&
            UnraidVersions.isPluginNewer(latestVersion, requireNotNull(installed.version)) &&
            (minimumOsVersion == null || osVersion == null || UnraidVersions.compare(minimumOsVersion, osVersion) <= 0)
    }

    private fun toUpdate(installed: UnraidPlugin, latest: UnraidPlugin) = SoftwareUpdate(
        name = installed.name,
        architecture = null,
        installedVersion = installed.version,
        availableVersion = latest.version,
        classification = UpdateClassification.UNKNOWN,
        repository = installed.pluginUrl
    )

    private fun InstalledPlugin.asInstalledApplication() = InstalledApplication(
        name = plugin.name,
        version = plugin.version,
        vendor = plugin.author,
        architecture = null,
        installedAt = Instant.ofEpochMilli(file.lastModified())
    )
}
