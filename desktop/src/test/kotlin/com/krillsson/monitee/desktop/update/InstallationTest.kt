package com.krillsson.monitee.desktop.update

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.nio.file.Files
import java.nio.file.Path

class InstallationTest {

    private val version = ReleaseVersion(0, 53, 0)

    private fun runner(answers: Map<String, CommandResult>) = CommandRunner { command ->
        answers[command.first()] ?: CommandResult(-2, "Cannot run program \"${command.first()}\"")
    }

    @ParameterizedTest
    @CsvSource(
        "amd64, amd64",
        "aarch64, arm64"
    )
    fun `recognises an app the deb installed`(osArch: String, debArch: String) {
        // Given
        val runner = runner(mapOf("dpkg-query" to CommandResult(0, "install ok installed")))

        // When
        val installation = Installation.detect("Linux", osArch, "/opt/monitee-desktop/bin/monitee-desktop", runner)

        // Then
        installation shouldBe Installation.Deb(debArch)
    }

    @Test
    fun `does not take a removed deb for an installed one`() {
        // Given
        val runner = runner(mapOf("dpkg-query" to CommandResult(0, "deinstall ok config-files")))

        // When
        val installation = Installation.detect("Linux", "amd64", null, runner)

        // Then
        installation shouldBe Installation.Unmanaged
    }

    @Test
    fun `installs an rpm with dnf where there is one`() {
        // Given
        val runner = runner(
            mapOf(
                "dpkg-query" to CommandResult(1, "dpkg-query: no packages found matching monitee-desktop"),
                "rpm" to CommandResult(0, "monitee-desktop-0.52.0-1.x86_64")
            )
        )

        // When
        val installation = Installation.detect("Linux", "amd64", null, runner, isOnPath = { it == "dnf" })

        // Then
        installation shouldBe Installation.Rpm("x86_64", Installation.DNF)
    }

    @Test
    fun `installs an rpm with zypper where there is no dnf`() {
        // Given
        val runner = runner(
            mapOf(
                "rpm" to CommandResult(0, "monitee-desktop-0.52.0-1.aarch64")
            )
        )

        // When
        val installation = Installation.detect("Linux", "aarch64", null, runner, isOnPath = { false })

        // Then
        installation shouldBe Installation.Rpm("aarch64", Installation.ZYPPER)
    }

    @Test
    fun `leaves an app no package manager knows about alone`() {
        // When
        val installation = Installation.detect("Linux", "amd64", null, runner(emptyMap()))

        // Then
        installation shouldBe Installation.Unmanaged
    }

    @Test
    fun `recognises an app the Windows installer put next to its uninstaller`(@TempDir app: Path) {
        // Given
        Files.createFile(app.resolve("unins000.exe"))
        val launcher = app.resolve("monitee-desktop").resolve("monitee-desktop.exe")

        // When
        val installation = Installation.detect("Windows 11", "amd64", launcher.toString(), runner(emptyMap()))

        // Then
        installation shouldBe Installation.WindowsSetup
    }

    @Test
    fun `leaves a Windows app that was not installed alone`(@TempDir app: Path) {
        // Given
        val launcher = app.resolve("monitee-desktop").resolve("monitee-desktop.exe")

        // When
        val installations = listOf(
            Installation.detect("Windows 11", "amd64", launcher.toString(), runner(emptyMap())),
            Installation.detect("Windows 11", "amd64", null, runner(emptyMap()))
        )

        // Then
        installations shouldBe listOf(Installation.Unmanaged, Installation.Unmanaged)
    }

    @Test
    fun `leaves a Mac app without Sparkle alone`() {
        // When
        val installation = Installation.detect("Mac OS X", "aarch64", "/Applications/Monitee Agent.app/Contents/MacOS/Monitee Agent", runner(emptyMap()))

        // Then
        installation shouldBe Installation.Unmanaged
    }

    @Test
    fun `updates a Mac app that has Sparkle with it`(@TempDir directory: Path) {
        // Given
        val contents = directory.resolve("Monitee Agent.app/Contents")
        Files.createDirectories(contents.resolve("Frameworks"))
        Files.createFile(contents.resolve("Frameworks/libmonitee-sparkle.dylib"))

        // When
        val installation = Installation.detect("Mac OS X", "aarch64", contents.resolve("MacOS/monitee-desktop").toString(), runner(emptyMap()))

        // Then
        installation.shouldBeInstanceOf<Installation.MacApp>()
    }

    @Test
    fun `names the assets each installation needs`() {
        // When
        val names = listOf(
            Installation.WindowsSetup.assetNames(version),
            Installation.Deb("amd64").assetNames(version),
            Installation.Rpm("x86_64", Installation.DNF).assetNames(version),
            Installation.Unmanaged.assetNames(version)
        )

        // Then
        names shouldBe listOf(
            listOf("sysapi_0.53.0.exe"),
            listOf("sysapi_0.53.0_all.deb", "monitee-desktop_0.53.0_amd64.deb"),
            listOf("sysapi-0.53.0.noarch.rpm", "monitee-desktop-0.53.0.x86_64.rpm"),
            emptyList()
        )
    }

    @Test
    fun `installs both debs in one apt transaction and keeps changed config files`() {
        // When
        val command = Installation.Deb("amd64").installCommand(listOf(Path.of("/tmp/u/sysapi_0.53.0_all.deb"), Path.of("/tmp/u/monitee-desktop_0.53.0_amd64.deb")))

        // Then
        command shouldBe listOf(
            "pkexec", "env", "DEBIAN_FRONTEND=noninteractive", "apt-get", "install", "-y", "-o", "Dpkg::Options::=--force-confold",
            "/tmp/u/sysapi_0.53.0_all.deb", "/tmp/u/monitee-desktop_0.53.0_amd64.deb"
        )
    }

    @Test
    fun `installs the rpms with the package manager it found`() {
        // When
        val command = Installation.Rpm("x86_64", Installation.ZYPPER).installCommand(listOf(Path.of("/tmp/u/a.rpm"), Path.of("/tmp/u/b.rpm")))

        // Then
        command shouldBe listOf("pkexec", "zypper", "--non-interactive", "install", "--allow-unsigned-rpm", "/tmp/u/a.rpm", "/tmp/u/b.rpm")
    }

    @Test
    fun `starts the Windows installer outside this app's process tree`() {
        // When
        val command = Installation.WindowsSetup.installCommand(listOf(Path.of("setup.exe")))

        // Then
        command shouldBe listOf("cmd", "/c", "start", "\"\"", "setup.exe", "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART")
    }
}
