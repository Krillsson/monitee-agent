package com.krillsson.monitee.desktop.update

import com.krillsson.monitee.process.CommandLookup
import com.krillsson.monitee.process.CommandRunner
import java.nio.file.Files
import java.nio.file.Path

sealed interface Installation {

    fun assetNames(version: ReleaseVersion): List<String>

    fun installCommand(files: List<Path>): List<String>

    val handsOverToInstaller: Boolean
        get() = false

    data object WindowsSetup : Installation {
        override val handsOverToInstaller = true

        override fun assetNames(version: ReleaseVersion) = listOf("sysapi_$version.exe")

        // Started through cmd so the installer is not in this app's process tree, which it kills with taskkill /T
        override fun installCommand(files: List<Path>) =
            listOf("cmd", "/c", "start", "\"\"", files.single().toString(), "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART")
    }

    data class Deb(val arch: String) : Installation {
        override fun assetNames(version: ReleaseVersion) =
            listOf("sysapi_${version}_all.deb", "monitee-desktop_${version}_$arch.deb")

        override fun installCommand(files: List<Path>) =
            listOf("pkexec", "env", "DEBIAN_FRONTEND=noninteractive", "apt-get", "install", "-y", "-o", "Dpkg::Options::=--force-confold") +
                files.map { it.toString() }
    }

    data class Rpm(val arch: String, val packageManager: List<String>) : Installation {
        override fun assetNames(version: ReleaseVersion) =
            listOf("sysapi-$version.noarch.rpm", "monitee-desktop-$version.$arch.rpm")

        override fun installCommand(files: List<Path>) = listOf("pkexec") + packageManager + files.map { it.toString() }
    }

    data class MacApp(val sparkle: Sparkle) : Installation {
        override fun assetNames(version: ReleaseVersion) = emptyList<String>()

        override fun installCommand(files: List<Path>) = emptyList<String>()
    }

    data object Unmanaged : Installation {
        override fun assetNames(version: ReleaseVersion) = emptyList<String>()

        override fun installCommand(files: List<Path>) = emptyList<String>()
    }

    companion object {
        val DNF = listOf("dnf", "install", "-y")
        val ZYPPER = listOf("zypper", "--non-interactive", "install", "--allow-unsigned-rpm")

        fun detect(
            osName: String,
            osArch: String,
            appPath: String?,
            runner: CommandRunner,
            isOnPath: (String) -> Boolean = CommandLookup::isOnPath
        ): Installation {
            val os = osName.lowercase()
            val arm = osArch in listOf("aarch64", "arm64")
            return when {
                os.startsWith("windows") -> windows(appPath)
                os.startsWith("linux") -> linux(arm, runner, isOnPath)
                os.startsWith("mac") -> Sparkle.library(appPath)?.let { MacApp(SparkleBridge(it)) } ?: Unmanaged
                else -> Unmanaged
            }
        }

        private fun windows(appPath: String?): Installation {
            val installDir = appPath?.let { Path.of(it).toAbsolutePath().parent?.parent }
            return when {
                installDir != null && Files.exists(installDir.resolve("unins000.exe")) -> WindowsSetup
                else -> Unmanaged
            }
        }

        private fun linux(arm: Boolean, runner: CommandRunner, isOnPath: (String) -> Boolean): Installation {
            return when {
                installedByDpkg(runner) -> Deb(if (arm) "arm64" else "amd64")
                runner.run(listOf("rpm", "-q", "monitee-desktop")).succeeded -> Rpm(if (arm) "aarch64" else "x86_64", if (isOnPath("dnf")) DNF else ZYPPER)
                else -> Unmanaged
            }
        }

        private fun installedByDpkg(runner: CommandRunner): Boolean {
            val result = runner.run(listOf("dpkg-query", "-W", "-f=\${Status}", "monitee-desktop"))
            return result.succeeded && result.output.trim() == "install ok installed"
        }
    }
}
