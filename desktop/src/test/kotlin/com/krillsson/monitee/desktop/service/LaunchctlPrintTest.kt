package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test

class LaunchctlPrintTest {

    @Test
    fun `reads a running daemon`() {
        // When
        val state = LaunchctlPrint.parse(CommandResult(0, fixture("launchctl-print-running.txt")), plistInstalled = true)

        // Then
        state shouldBe ServiceState.Running(restarts = 0)
    }

    @Test
    fun `reads a loaded daemon that is not running as stopped`() {
        // When
        val state = LaunchctlPrint.parse(CommandResult(0, fixture("launchctl-print-not-running.txt")), plistInstalled = true)

        // Then
        state shouldBe ServiceState.Stopped
    }

    @Test
    fun `reads a daemon waiting to respawn after exiting with an error as failing`() {
        // When
        val state = LaunchctlPrint.parse(CommandResult(0, fixture("launchctl-print-crashing.txt")), plistInstalled = true)

        // Then
        state.shouldBeInstanceOf<ServiceState.Failing>()
    }

    @Test
    fun `reads an unloaded daemon whose plist is installed as stopped`() {
        // When
        val state = LaunchctlPrint.parse(CommandResult(113, fixture("launchctl-print-missing.txt")), plistInstalled = true)

        // Then
        state shouldBe ServiceState.Stopped
    }

    @Test
    fun `reads a daemon without a plist as not installed`() {
        // When
        val state = LaunchctlPrint.parse(CommandResult(113, fixture("launchctl-print-missing.txt")), plistInstalled = false)

        // Then
        state shouldBe ServiceState.NotInstalled
    }
}
