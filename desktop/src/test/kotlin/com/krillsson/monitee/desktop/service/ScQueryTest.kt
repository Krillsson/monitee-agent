package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandResult
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test

class ScQueryTest {

    @Test
    fun `reads a running service`() {
        // When
        val state = ScQuery.parse(CommandResult(0, fixture("sc-query-running.txt")))

        // Then
        state shouldBe ServiceState.Running()
    }

    @Test
    fun `reads a service that was never started as stopped`() {
        // When
        val state = ScQuery.parse(CommandResult(0, fixture("sc-query-stopped.txt")))

        // Then
        state shouldBe ServiceState.Stopped
    }

    @Test
    fun `reads a service that ended unexpectedly as failing`() {
        // When
        val state = ScQuery.parse(CommandResult(0, fixture("sc-query-crashed.txt")))

        // Then
        state.shouldBeInstanceOf<ServiceState.Failing>()
    }

    @Test
    fun `reads a missing service as not installed`() {
        // When
        val state = ScQuery.parse(CommandResult(1060, fixture("sc-query-missing.txt")))

        // Then
        state shouldBe ServiceState.NotInstalled
    }
}
