package com.krillsson.sysapi.softwareupdates

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class InstalledSoftwareTest {

    @Test
    fun `links an update to the installed application with the same name and architecture`() {
        // Given
        val amd64 = installedApplication("libc6", "amd64")
        val i386 = installedApplication("libc6", "i386")
        val update = softwareUpdate("libc6", "i386")
        val software = installedSoftware(listOf(amd64, i386), listOf(update))

        // When
        val application = software.applicationFor(update)
        val amd64Update = software.updateFor(amd64)
        val i386Update = software.updateFor(i386)

        // Then
        application shouldBe i386
        amd64Update shouldBe null
        i386Update shouldBe update
    }

    @Test
    fun `links by name alone when one side records no architecture`() {
        // Given
        val application = installedApplication("pkg", architecture = null)
        val update = softwareUpdate("pkg", architecture = null)
        val software = installedSoftware(listOf(application), listOf(update))

        // When
        val linkedApplication = software.applicationFor(update)
        val linkedUpdate = software.updateFor(application)

        // Then
        linkedApplication shouldBe application
        linkedUpdate shouldBe update
    }

    @Test
    fun `does not link by name when the architectures differ`() {
        // Given
        val application = installedApplication("libc6", "amd64")
        val update = softwareUpdate("libc6", "arm64")
        val software = installedSoftware(listOf(application), listOf(update))

        // When
        val linkedApplication = software.applicationFor(update)

        // Then
        linkedApplication shouldBe null
    }

    @Test
    fun `does not guess between applications of the same name when the update has no architecture`() {
        // Given
        val update = softwareUpdate("libc6", architecture = null)
        val software = installedSoftware(
            listOf(installedApplication("libc6", "amd64"), installedApplication("libc6", "i386")),
            listOf(update)
        )

        // When
        val linkedApplication = software.applicationFor(update)

        // Then
        linkedApplication shouldBe null
    }

    @Test
    fun `leaves a package the upgrade newly installs unlinked`() {
        // Given
        val update = softwareUpdate("linux-image-6.1.0-40-amd64")
        val software = installedSoftware(listOf(installedApplication("linux-image-6.1.0-39-amd64")), listOf(update))

        // When
        val linkedApplication = software.applicationFor(update)

        // Then
        linkedApplication shouldBe null
    }

    @Test
    fun `counts only the security updates`() {
        // Given
        val updates = listedUpdates(
            softwareUpdate("openssl"),
            softwareUpdate("curl", classification = UpdateClassification.OTHER),
            softwareUpdate("tzdata", classification = UpdateClassification.UNKNOWN)
        )

        // When
        val securityCount = updates.securityCount

        // Then
        securityCount shouldBe 1
    }
}
