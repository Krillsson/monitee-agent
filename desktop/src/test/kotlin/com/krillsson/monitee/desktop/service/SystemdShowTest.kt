package com.krillsson.monitee.desktop.service

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SystemdShowTest {

    private fun show(loadState: String, activeState: String, subState: String, restarts: Int = 0) =
        "NRestarts=$restarts\nLoadState=$loadState\nActiveState=$activeState\nSubState=$subState\n"

    @ParameterizedTest
    @CsvSource(
        "loaded, inactive, dead, Stopped",
        "loaded, activating, start, Starting",
        "loaded, deactivating, stop-sigterm, Stopping",
        "not-found, inactive, dead, NotInstalled"
    )
    fun `maps what systemd reports`(loadState: String, activeState: String, subState: String, expected: String) {
        // When
        val state = SystemdShow.parse(show(loadState, activeState, subState))

        // Then
        state.toString() shouldBe expected
    }

    @Test
    fun `counts the restarts of a running service`() {
        // When
        val state = SystemdShow.parse(show("loaded", "active", "running", restarts = 3))

        // Then
        state shouldBe ServiceState.Running(restarts = 3)
    }

    @Test
    fun `reports a service waiting to restart after a crash as failing`() {
        // When
        val state = SystemdShow.parse(show("loaded", "activating", "auto-restart", restarts = 5))

        // Then
        state.shouldBeInstanceOf<ServiceState.Failing>()
    }

    @Test
    fun `reports a failed service as failing`() {
        // When
        val state = SystemdShow.parse(show("loaded", "failed", "failed"))

        // Then
        state.shouldBeInstanceOf<ServiceState.Failing>()
    }
}
