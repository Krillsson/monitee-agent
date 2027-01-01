package com.krillsson.monitee.desktop.update

import com.krillsson.monitee.process.CommandResult
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.nio.file.Path

class UpdaterTest {

    private val version = ReleaseVersion(0, 53, 0)
    private val page = "https://github.com/Krillsson/monitee-agent/releases/tag/0.53.0"
    private val download = "https://github.com/Krillsson/monitee-agent/releases/download/0.53.0/"

    private fun asset(name: String, url: String = download + name, digest: String? = "sha256:ab") = ReleaseAsset(name, url, digest)

    private val debRelease = Release(
        tag = "0.53.0",
        pageUrl = page,
        assets = listOf(asset("sysapi_0.53.0_all.deb"), asset("monitee-desktop_0.53.0_amd64.deb"), asset("monitee-desktop-0.53.0.x86_64.rpm"))
    )

    @Test
    fun `installs the assets the installation needs`() {
        // When
        val plan = planUpdate(Installation.Deb("amd64"), version, debRelease)

        // Then
        plan shouldBe UpdatePlan.Install(listOf(asset("sysapi_0.53.0_all.deb"), asset("monitee-desktop_0.53.0_amd64.deb")))
    }

    @Test
    fun `sends the user to the release when an asset is missing`() {
        // When
        val plan = planUpdate(Installation.Rpm("x86_64", Installation.DNF), version, debRelease)

        // Then
        plan shouldBe UpdatePlan.OpenPage(page)
    }

    @Test
    fun `sends the user to the release when nothing installed the app`() {
        // When
        val plan = planUpdate(Installation.Unmanaged, version, debRelease)

        // Then
        plan shouldBe UpdatePlan.OpenPage(page)
    }

    @Test
    fun `sends the user to the release when GitHub has no answer`() {
        // When
        val plan = planUpdate(Installation.Deb("amd64"), version, null)

        // Then
        plan shouldBe UpdatePlan.OpenPage(page)
    }

    @Test
    fun `does not install a release for another tag`() {
        // When
        val plan = planUpdate(Installation.Deb("amd64"), version, debRelease.copy(tag = "0.54.0"))

        // Then
        plan shouldBe UpdatePlan.OpenPage(page)
    }

    @ParameterizedTest
    @CsvSource(
        "https://example.com/sysapi_0.53.0_all.deb, sha256:ab",
        "https://github.com/Krillsson/monitee-agent/releases/download/0.53.0/sysapi_0.53.0_all.deb, ",
        "https://github.com/Krillsson/monitee-agent/releases/download/0.53.0/sysapi_0.53.0_all.deb, md5:ab"
    )
    fun `does not install an asset it cannot trust`(url: String, digest: String?) {
        // Given
        val release = debRelease.copy(assets = listOf(asset("sysapi_0.53.0_all.deb", url, digest), asset("monitee-desktop_0.53.0_amd64.deb")))

        // When
        val plan = planUpdate(Installation.Deb("amd64"), version, release)

        // Then
        plan shouldBe UpdatePlan.OpenPage(page)
    }

    @ParameterizedTest
    @CsvSource(
        "0, Installed",
        "126, The update was not authorised",
        "127, The update was not authorised",
        "100, The update failed with exit code 100"
    )
    fun `reports how the package manager did`(exitCode: Int, expected: String) {
        // Given
        val releases: GithubReleases = mockk {
            every { release(version) } returns debRelease
            every { download(any(), any()) } answers { secondArg<Path>().resolve(firstArg<ReleaseAsset>().name) }
        }
        val updater = Updater(Installation.Deb("amd64"), releases, { CommandResult(exitCode, "") }, { error("not started") }, Browser("Linux"))

        // When
        val outcome = updater.update(version)

        // Then
        outcome shouldBe when (expected) {
            "Installed" -> UpdateOutcome.Installed
            else -> UpdateOutcome.Failed(expected)
        }
    }

    @Test
    fun `installs nothing when a download fails`() {
        // Given
        val releases: GithubReleases = mockk {
            every { release(version) } returns debRelease
            every { download(any(), any()) } returns null
        }
        val updater = Updater(Installation.Deb("amd64"), releases, { error("not installed") }, { error("not started") }, Browser("Linux"))

        // When
        val outcome = updater.update(version)

        // Then
        outcome shouldBe UpdateOutcome.Failed("The download failed or did not match the release")
    }

    @Test
    fun `hands over to the Windows installer without waiting for it`() {
        // Given
        val release = Release("0.53.0", page, listOf(asset("sysapi_0.53.0.exe")))
        val releases: GithubReleases = mockk {
            every { release(version) } returns release
            every { download(any(), any()) } answers { secondArg<Path>().resolve(firstArg<ReleaseAsset>().name) }
        }
        val started = mutableListOf<List<String>>()
        val updater = Updater(Installation.WindowsSetup, releases, { error("not waited for") }, { started.add(it) }, Browser("Windows 11"))

        // When
        val outcome = updater.update(version)

        // Then
        outcome shouldBe UpdateOutcome.InstallerStarted
        started.single().take(4) shouldBe listOf("cmd", "/c", "start", "\"\"")
    }

    @ParameterizedTest
    @CsvSource("true, ", "false, Could not start the updater")
    fun `leaves the update of the Mac app to Sparkle`(started: Boolean, failure: String?) {
        // Given
        var checks = 0
        val sparkle = Sparkle { checks++; started }
        val updater = Updater(Installation.MacApp(sparkle), mockk(), { error("not installed") }, { error("not started") }, Browser("Mac OS X"))

        // When
        val outcome = updater.update(version)

        // Then
        checks shouldBe 1
        outcome shouldBe (failure?.let(UpdateOutcome::Failed) ?: UpdateOutcome.InstallerStarted)
    }

    @Test
    fun `opens the release page in the browser when it cannot install`() {
        // Given
        val releases: GithubReleases = mockk { every { release(version) } returns debRelease }
        val ran = mutableListOf<List<String>>()
        val updater = Updater(Installation.Unmanaged, releases, { ran.add(it); CommandResult(0, "") }, { error("not started") }, Browser("Mac OS X"))

        // When
        val outcome = updater.update(version)

        // Then
        outcome shouldBe UpdateOutcome.PageOpened
        ran shouldBe listOf(listOf("open", page))
    }
}
