package com.krillsson.monitee.process

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullAndEmptySource
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

class CommandLookupTest {

    @Test
    @EnabledOnOs(OS.LINUX, OS.MAC)
    fun `finds a command that is on the path`() {
        // When
        val exists = CommandLookup.isOnPath("sh")

        // Then
        exists shouldBe true
    }

    @Test
    fun `does not find a command that is not there`() {
        // When
        val exists = CommandLookup.isOnPath("definitely-not-a-real-command")

        // Then
        exists shouldBe false
    }

    @ParameterizedTest
    @ValueSource(strings = ["sh;b", "../sh", "-sh", ""])
    fun `does not look up a command name that is not a plain name`(command: String) {
        // When
        val found = CommandLookup.findOnPath(command, "/bin:/usr/bin")

        // Then
        found shouldBe null
    }

    @Test
    fun `finds an executable in the first path directory that has it`(@TempDir directory: File) {
        // Given
        val first = File(directory, "first").apply { mkdirs() }
        val second = File(directory, "second").apply { mkdirs() }
        File(second, "tool").apply { writeText(""); setExecutable(true) }

        // When
        val found = CommandLookup.findOnPath("tool", listOf(first.path, second.path).joinToString(File.pathSeparator))

        // Then
        found shouldBe File(second, "tool")
    }

    @Test
    fun `finds an executable by one of the given extensions`(@TempDir directory: File) {
        // Given
        File(directory, "ping.exe").apply { writeText(""); setExecutable(true) }

        // When
        val found = CommandLookup.findOnPath("ping", directory.path, listOf(".COM", ".exe"))

        // Then
        found shouldBe File(directory, "ping.exe")
    }

    @Test
    @EnabledOnOs(OS.LINUX, OS.MAC)
    fun `skips a file on the path that is not executable`(@TempDir directory: File) {
        // Given
        File(directory, "tool").apply { writeText(""); setExecutable(false) }

        // When
        val found = CommandLookup.findOnPath("tool", directory.path)

        // Then
        found shouldBe null
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = ["  "])
    fun `searches the usual system directories when PATH is not set`(path: String?) {
        // When
        val searchPath = CommandLookup.searchPath(path)

        // Then
        searchPath shouldBe "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
    }

    @Test
    fun `searches PATH when it is set`() {
        // When
        val searchPath = CommandLookup.searchPath("/opt/bin:/usr/bin")

        // Then
        searchPath shouldBe "/opt/bin:/usr/bin"
    }

    @ParameterizedTest
    @NullAndEmptySource
    fun `tries no extensions when PATHEXT is not set`(pathExt: String?) {
        // When
        val extensions = CommandLookup.extensions(pathExt)

        // Then
        extensions shouldBe emptyList()
    }

    @Test
    fun `tries every extension in PATHEXT`() {
        // Given
        val pathExt = listOf(".COM", ".EXE", ".BAT").joinToString(File.pathSeparator)

        // When
        val extensions = CommandLookup.extensions(pathExt)

        // Then
        extensions shouldBe listOf(".COM", ".EXE", ".BAT")
    }
}
