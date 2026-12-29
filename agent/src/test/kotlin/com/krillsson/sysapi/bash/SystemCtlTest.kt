package com.krillsson.sysapi.bash

import com.krillsson.sysapi.JacksonConfiguration
import com.krillsson.monitee.process.CommandRunner
import com.krillsson.monitee.process.CommandResult as ProcessResult
import com.krillsson.sysapi.systemd.CommandResult
import com.krillsson.sysapi.systemd.SystemDaemonCommand
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SystemCtlTest {

    private val listedServices = """[{"unit":"ssh.service","load":"loaded","active":"active","sub":"running","description":"OpenBSD Secure Shell server"}]"""

    private fun systemCtl(serviceCommandExitCode: Int = 0) = SystemCtl(JacksonConfiguration.applicationObjectMapper(), CommandRunner { command ->
        when (command) {
            listOf("systemctl", "--output=json", "--type=service", "--all") -> ProcessResult(0, listedServices)
            else -> ProcessResult(serviceCommandExitCode, "")
        }
    })

    @Test
    fun `passes the unit to systemctl show as its own argument`() {
        // When
        val command = SystemCtl.serviceDetailsCommand("getty@tty1.service")

        // Then
        command shouldBe listOf("systemctl", "show", "--no-pager", "getty@tty1.service")
    }

    @Test
    fun `turns a service command into the systemctl verb`() {
        // When
        val command = SystemCtl.serviceCommand(SystemDaemonCommand.RESTART, "ssh.service")

        // Then
        command shouldBe listOf("systemctl", "restart", "ssh.service")
    }

    @ParameterizedTest
    @ValueSource(strings = ["a;b", "--root=/tmp", "\$(b)"])
    fun `refuses to run a service command for something that is not a unit name`(serviceName: String) {
        // Given
        val systemCtl = systemCtl()

        // When
        val result = systemCtl.performCommandWithService(serviceName, SystemDaemonCommand.STOP)

        // Then
        result.shouldBeInstanceOf<CommandResult.Failed>()
        result.error.message shouldContain "is not a unit name"
    }

    @Test
    fun `finds no details for something that is not a unit name`() {
        // Given
        val systemCtl = systemCtl()

        // When
        val details = systemCtl.serviceDetails("a;b")

        // Then
        details shouldBe null
    }

    @Test
    fun `carries out a service command that systemctl accepts`() {
        // Given
        val systemCtl = systemCtl(serviceCommandExitCode = 0)

        // When
        val result = systemCtl.performCommandWithService("ssh.service", SystemDaemonCommand.RESTART)

        // Then
        result shouldBe CommandResult.Success
    }

    @Test
    fun `reports the exit code of a service command that systemctl rejects`() {
        // Given
        val systemCtl = systemCtl(serviceCommandExitCode = 5)

        // When
        val result = systemCtl.performCommandWithService("ssh.service", SystemDaemonCommand.RESTART)

        // Then
        result.shouldBeInstanceOf<CommandResult.Failed>()
        result.error.message shouldBe "Failed with 5"
    }

    @Test
    fun `reports a unit systemctl does not list as missing`() {
        // Given
        val systemCtl = systemCtl()

        // When
        val result = systemCtl.performCommandWithService("cron.service", SystemDaemonCommand.START)

        // Then
        result.shouldBeInstanceOf<CommandResult.Failed>()
        result.error.message shouldContain "cron.service does not exist"
    }
}
