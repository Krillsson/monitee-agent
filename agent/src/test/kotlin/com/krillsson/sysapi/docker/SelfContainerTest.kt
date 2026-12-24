package com.krillsson.sysapi.docker

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

class SelfContainerTest {

    @TempDir
    lateinit var root: File

    private val containerId = "3f4e5d6c7b8a99887766554433221100ffeeddccbbaa99887766554433221100"

    private fun selfContainer(hostName: String = "server") = SelfContainer(root) { hostName }

    private fun write(path: String, content: String = "") {
        File(root, path).apply { parentFile.mkdirs() }.writeText(content)
    }

    @ParameterizedTest
    @ValueSource(strings = ["/.dockerenv", "/run/.containerenv"])
    fun `is in a container when the runtime left its marker file`(markerFile: String) {
        // Given
        write(markerFile)

        // When
        val inContainer = selfContainer().isInContainer()

        // Then
        inContainer shouldBe true
    }

    @Test
    fun `is in a container when its own id can be read from mountinfo`() {
        // Given
        write(
            "/proc/self/mountinfo",
            "1234 1200 8:1 /var/lib/docker/containers/$containerId/hostname /etc/hostname rw,relatime - ext4 /dev/sda1 rw\n"
        )

        // When
        val selfContainer = selfContainer()

        // Then
        selfContainer.isInContainer() shouldBe true
        selfContainer.isSelf(containerId.take(12)) shouldBe true
    }

    @Test
    fun `is in a container when the host name is a short container id`() {
        // When
        val inContainer = selfContainer(hostName = containerId.take(12)).isInContainer()

        // Then
        inContainer shouldBe true
    }

    @Test
    fun `is not in a container without a marker file or a container id`() {
        // When
        val inContainer = selfContainer().isInContainer()

        // Then
        inContainer shouldBe false
    }
}
