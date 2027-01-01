package com.krillsson.monitee.desktop.update

import com.krillsson.monitee.process.CommandRunner
import java.nio.file.Files

sealed interface UpdatePlan {
    data class Install(val assets: List<ReleaseAsset>) : UpdatePlan
    data class OpenPage(val url: String) : UpdatePlan
}

sealed interface UpdateOutcome {
    data object Installed : UpdateOutcome
    data object InstallerStarted : UpdateOutcome
    data object PageOpened : UpdateOutcome
    data class Failed(val message: String) : UpdateOutcome
}

fun planUpdate(installation: Installation, version: ReleaseVersion, release: Release?): UpdatePlan {
    val names = installation.assetNames(version)
    val assets = names.mapNotNull { name -> release?.assets?.firstOrNull { it.name == name } }
    val trusted = assets.all { it.downloadUrl.startsWith(GithubReleases.DOWNLOAD_URL) && it.digest?.startsWith("sha256:") == true }
    return when {
        release == null || release.tag != version.toString() -> UpdatePlan.OpenPage(GithubReleases.pageOf(version))
        names.isNotEmpty() && assets.size == names.size && trusted -> UpdatePlan.Install(assets)
        else -> UpdatePlan.OpenPage(GithubReleases.pageOf(version))
    }
}

class Updater(
    private val installation: Installation,
    private val releases: GithubReleases,
    private val runner: CommandRunner,
    private val starter: ProcessStarter,
    private val browser: Browser
) {

    fun update(version: ReleaseVersion): UpdateOutcome = when (installation) {
        is Installation.MacApp -> sparkle(installation.sparkle)
        else -> when (val plan = planUpdate(installation, version, releases.release(version))) {
            is UpdatePlan.OpenPage -> openPage(plan.url)
            is UpdatePlan.Install -> install(plan.assets)
        }
    }

    private fun sparkle(sparkle: Sparkle): UpdateOutcome = when {
        sparkle.checkForUpdates() -> UpdateOutcome.InstallerStarted
        else -> UpdateOutcome.Failed("Could not start the updater")
    }

    private fun openPage(url: String): UpdateOutcome {
        val result = runner.run(browser.command(url))
        return when {
            result.succeeded -> UpdateOutcome.PageOpened
            else -> UpdateOutcome.Failed("Could not open $url")
        }
    }

    private fun install(assets: List<ReleaseAsset>): UpdateOutcome {
        val directory = Files.createTempDirectory("monitee-update")
        val files = assets.mapNotNull { releases.download(it, directory) }
        return when {
            files.size != assets.size -> UpdateOutcome.Failed("The download failed or did not match the release")
            installation.handsOverToInstaller -> handOver(installation.installCommand(files))
            else -> outcomeOf(runner.run(installation.installCommand(files)).exitCode)
        }
    }

    private fun handOver(command: List<String>): UpdateOutcome = when {
        starter.start(command) -> UpdateOutcome.InstallerStarted
        else -> UpdateOutcome.Failed("Could not start the installer")
    }

    private fun outcomeOf(exitCode: Int): UpdateOutcome = when {
        exitCode == 0 -> UpdateOutcome.Installed
        exitCode in PKEXEC_NOT_AUTHORISED -> UpdateOutcome.Failed("The update was not authorised")
        else -> UpdateOutcome.Failed("The update failed with exit code $exitCode")
    }

    companion object {
        private val PKEXEC_NOT_AUTHORISED = listOf(126, 127)
    }
}
