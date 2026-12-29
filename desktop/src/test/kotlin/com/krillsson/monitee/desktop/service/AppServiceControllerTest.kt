package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AppServiceControllerTest {

    private val helper = File("/Applications/Monitee Agent.app/Contents/MacOS/monitee-agent-helper")

    private fun controller(status: CommandResult, launchctl: CommandResult = CommandResult(113, ""), calls: MutableList<List<String>> = mutableListOf()) =
        AppServiceController(CommandRunner { command ->
            calls += command
            when {
                command.first() == "launchctl" -> launchctl
                command.last() == "status" -> status
                else -> CommandResult(0, "")
            }
        }, helper)

    @Test
    fun `reads a registered daemon from launchctl`() {
        // Given
        val controller = controller(CommandResult(0, "enabled\n"), launchctl = CommandResult(0, fixture("launchctl-print-running.txt")))

        // When
        val state = controller.state()

        // Then
        state shouldBe ServiceState.Running(restarts = 0)
    }

    @Test
    fun `reads a daemon that was never registered as stopped so it can be started`() {
        // When
        val state = controller(CommandResult(0, "not-registered\n")).state()

        // Then
        state shouldBe ServiceState.Stopped
    }

    @Test
    fun `asks for approval in System Settings while the daemon waits for it`() {
        // When
        val state = controller(CommandResult(0, "requires-approval\n")).state()

        // Then
        state shouldBe ServiceState.Failing(AppServiceController.APPROVAL_HINT)
    }

    @Test
    fun `explains that only a signed app can run the agent when macOS cannot find the daemon`() {
        // When
        val state = controller(CommandResult(0, "not-found\n")).state()

        // Then
        state shouldBe ServiceState.Unknown(AppServiceController.NOT_FOUND_HINT)
    }

    @Test
    fun `reports what the helper said when it fails`() {
        // When
        val state = controller(CommandResult(1, "", "dyld: missing symbol")).state()

        // Then
        state shouldBe ServiceState.Unknown("dyld: missing symbol")
    }

    @Test
    fun `starts and stops the agent by registering and unregistering the daemon`() {
        // Given
        val calls = mutableListOf<List<String>>()
        val controller = controller(CommandResult(0, "enabled"), calls = calls)

        // When
        controller.restart()

        // Then
        calls shouldBe listOf(listOf(helper.path, "unregister"), listOf(helper.path, "register"))
    }

    @Test
    fun `does not register again when unregistering fails`() {
        // Given
        val calls = mutableListOf<List<String>>()
        val controller = AppServiceController(CommandRunner { command -> calls += command; CommandResult(1, "", "denied") }, helper)

        // When
        val result = controller.restart()

        // Then
        result.stderr shouldBe "denied"
        calls shouldBe listOf(listOf(helper.path, "unregister"))
    }

    @Test
    fun `finds the helper next to the app's launcher`(@TempDir app: File) {
        // Given
        val launcher = File(app, "monitee-desktop")
        File(app, AppServiceController.HELPER).apply { writeText(""); setExecutable(true) }

        // When
        val found = AppServiceController.helper(launcher.path)

        // Then
        found shouldBe File(app, AppServiceController.HELPER)
    }

    @Test
    fun `has no helper outside the macOS app`(@TempDir app: File) {
        // When
        val found = listOf(AppServiceController.helper(File(app, "monitee-desktop").path), AppServiceController.helper(null))

        // Then
        found shouldBe listOf(null, null)
    }
}
