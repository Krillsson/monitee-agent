package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.File

class AppFirstLaunchTest {

    private val helper = File("/Applications/Monitee Agent.app/Contents/MacOS/monitee-agent-helper")

    private class MemoryStore(var done: Boolean = false) : FirstLaunchStore {
        override fun done() = done
        override fun markDone() {
            done = true
        }
    }

    private fun launch(store: FirstLaunchStore, status: String, zipServiceInstalled: Boolean, calls: MutableList<String>) =
        AppFirstLaunch(store, CommandRunner { command ->
            calls += command.last()
            CommandResult(0, if (command.last() == "status") "$status\n" else "")
        }, helper, zipServiceInstalled)

    @Test
    fun `adds the login item and registers the agent the first time the app opens`() {
        // Given
        val calls = mutableListOf<String>()
        val store = MemoryStore()

        // When
        launch(store, "not-registered", zipServiceInstalled = false, calls).run()

        // Then
        calls shouldBe listOf("status", "register-login-item", "register")
        store.done shouldBe true
    }

    @Test
    fun `leaves the agent alone when the zip already installed it as a service`() {
        // Given
        val calls = mutableListOf<String>()

        // When
        launch(MemoryStore(), "not-registered", zipServiceInstalled = true, calls).run()

        // Then
        calls shouldBe listOf("status", "register-login-item")
    }

    @Test
    fun `does not register a daemon that is already registered`() {
        // Given
        val calls = mutableListOf<String>()

        // When
        launch(MemoryStore(), "enabled", zipServiceInstalled = false, calls).run()

        // Then
        calls shouldBe listOf("status", "register-login-item")
    }

    @Test
    fun `tries again next time when macOS cannot find the service in an unsigned build`() {
        // Given
        val calls = mutableListOf<String>()
        val store = MemoryStore()

        // When
        launch(store, "not-found", zipServiceInstalled = false, calls).run()

        // Then
        calls shouldBe listOf("status")
        store.done shouldBe false
    }

    @Test
    fun `does nothing once it has run so a stopped agent stays stopped`() {
        // Given
        val calls = mutableListOf<String>()

        // When
        launch(MemoryStore(done = true), "not-registered", zipServiceInstalled = false, calls).run()

        // Then
        calls shouldBe emptyList()
    }
}
