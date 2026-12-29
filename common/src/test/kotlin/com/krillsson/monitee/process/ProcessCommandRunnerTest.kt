package com.krillsson.monitee.process

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

@EnabledOnOs(OS.LINUX, OS.MAC)
class ProcessCommandRunnerTest {

    private val runner = ProcessCommandRunner()

    @ParameterizedTest
    @ValueSource(strings = ["a;b", "a' ; b ; '", "\$(b)", "a | b", "a && b", "a > b"])
    fun `passes arguments to the program without a shell interpreting them`(argument: String) {
        // When
        val result = runner.run(listOf("printf", "%s", argument))

        // Then
        result.stdout shouldBe argument
    }

    @Test
    fun `keeps what the program writes to stderr apart from stdout`() {
        // When
        val result = runner.run(listOf("sh", "-c", "echo out; echo err >&2"))

        // Then
        result shouldBe CommandResult(exitCode = 0, stdout = "out\n", stderr = "err\n")
    }

    @Test
    fun `reports the exit code of the program it runs`() {
        // When
        val result = runner.run(listOf("sh", "-c", "exit 3"))

        // Then
        result.exitCode shouldBe 3
    }

    @Test
    fun `stops a program and what it started once it runs past the timeout`() {
        // Given
        val runner = ProcessCommandRunner(timeoutSeconds = 1)

        // When
        val result = runner.run(listOf("sh", "-c", "echo started; sleep 30; echo finished"))

        // Then
        result shouldBe CommandResult(exitCode = ProcessCommandRunner.TIMED_OUT, stdout = "started\n")
    }

    @Test
    fun `reports a program that cannot be started`() {
        // When
        val result = runner.run(listOf("definitely-not-a-real-command"))

        // Then
        result.exitCode shouldBe ProcessCommandRunner.NOT_STARTED
    }

    @Test
    fun `does not leave a program waiting for input`() {
        // When
        val result = runner.run(listOf("cat"))

        // Then
        result shouldBe CommandResult(exitCode = 0, stdout = "")
    }
}
