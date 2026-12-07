package com.krillsson.sysapi.softwareupdates.unraid

import com.krillsson.sysapi.core.monitoring.START_OF_TIME
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.softwareupdates.UpdateClassification
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class UnraidPluginSoftwareTest {

    @TempDir
    lateinit var directory: File

    private val client = mockk<UnraidUpdateClient>()

    private fun software(osVersion: String = "7.1.4"): UnraidPluginSoftware {
        val varIni = File(directory, "var.ini").apply { writeText("version=\"$osVersion\"\n") }
        val plugins = File(directory, "plugins").apply { mkdirs() }
        return UnraidPluginSoftware(UnraidHost(varIni, plugins), client)
    }

    private fun install(name: String, version: String) {
        File(directory, "plugins").apply { mkdirs() }.resolve("$name.plg").writeText(pluginFile(name, version))
    }

    @Test
    fun `lists the installed plugins with the updates their plugin urls offer`() {
        // Given
        val software = software()
        install("unassigned.devices", "2024.12.01")
        install("community.applications", "2025.01.01")
        every { client.pluginFile(pluginUrl("unassigned.devices")) } returns Result.success(pluginFile("unassigned.devices", "2025.02.14"))
        every { client.pluginFile(pluginUrl("community.applications")) } returns Result.success(pluginFile("community.applications", "2025.01.01"))

        // When
        val installed = software.read(START_OF_TIME)

        // Then
        installed.applications.map { it.name to it.version } shouldContainExactly listOf(
            "community.applications" to "2025.01.01",
            "unassigned.devices" to "2024.12.01"
        )
        val update = installed.pendingUpdates.shouldBeInstanceOf<PendingUpdates.Listed>().updates.single()
        (update.name to update.availableVersion) shouldBe ("unassigned.devices" to "2025.02.14")
        update.classification shouldBe UpdateClassification.UNKNOWN
        installed.applicationFor(update)?.version shouldBe "2024.12.01"
    }

    @Test
    fun `holds back an update that needs a newer unraid`() {
        // Given
        val software = software(osVersion = "6.12.10")
        install("unassigned.devices", "2024.12.01")
        every { client.pluginFile(any()) } returns Result.success(pluginFile("unassigned.devices", "2025.02.14", min = "7.0.0"))

        // When
        val installed = software.read(START_OF_TIME)

        // Then
        installed.pendingUpdates shouldBe PendingUpdates.Listed(emptyList(), START_OF_TIME)
    }

    @Test
    fun `leaves out the operating system's own plugin file`() {
        // Given
        val software = software()
        install("unRAIDServer", "7.1.4")

        // When
        val installed = software.read(START_OF_TIME)

        // Then
        installed.applications shouldBe emptyList()
    }

    @Test
    fun `lists the plugins that answered when others could not be reached`() {
        // Given
        val software = software()
        install("unassigned.devices", "2024.12.01")
        install("community.applications", "2025.01.01")
        every { client.pluginFile(pluginUrl("unassigned.devices")) } returns Result.success(pluginFile("unassigned.devices", "2025.02.14"))
        every { client.pluginFile(pluginUrl("community.applications")) } returns Result.failure(IllegalStateException("timeout"))

        // When
        val installed = software.read(START_OF_TIME)

        // Then
        installed.pendingUpdates.shouldBeInstanceOf<PendingUpdates.Listed>().updates.map { it.name } shouldBe listOf("unassigned.devices")
    }

    @Test
    fun `reports updates as unlisted rather than up to date when no plugin could be reached`() {
        // Given
        val software = software()
        install("unassigned.devices", "2024.12.01")
        every { client.pluginFile(any()) } returns Result.failure(IllegalStateException("timeout"))

        // When
        val installed = software.read(START_OF_TIME)

        // Then
        installed.pendingUpdates shouldBe PendingUpdates.Unlisted(UnraidPluginSoftware.UNREACHABLE_REASON)
    }
}
