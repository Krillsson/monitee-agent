package com.krillsson.sysapi.localapi

import com.krillsson.sysapi.workload.TestClock
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class AgentLifecycleTest {

    private val clock = TestClock(Instant.parse("2026-12-24T10:00:00Z"))
    private val lifecycle = AgentLifecycle(clock.clock)

    @Test
    fun `starts out starting`() {
        // When
        val current = lifecycle.current

        // Then
        current shouldBe LifecycleEvent(Instant.parse("2026-12-24T10:00:00Z"), LifecycleState.STARTING)
    }

    @Test
    fun `records each step with the time it happened`() {
        // Given
        clock.advance(Duration.ofSeconds(12))
        lifecycle.onReady()
        clock.advance(Duration.ofHours(1))

        // When
        lifecycle.onClosing()

        // Then
        lifecycle.events() shouldContainExactly listOf(
            LifecycleEvent(Instant.parse("2026-12-24T10:00:00Z"), LifecycleState.STARTING),
            LifecycleEvent(Instant.parse("2026-12-24T10:00:12Z"), LifecycleState.RUNNING),
            LifecycleEvent(Instant.parse("2026-12-24T11:00:12Z"), LifecycleState.STOPPING)
        )
    }

    @Test
    fun `stays stopping when a ready event arrives late`() {
        // Given
        lifecycle.onClosing()

        // When
        lifecycle.onReady()

        // Then
        lifecycle.current.state shouldBe LifecycleState.STOPPING
    }

    @Test
    fun `records a repeated event once`() {
        // Given
        lifecycle.onReady()
        clock.advance(Duration.ofMinutes(5))

        // When
        lifecycle.onReady()

        // Then
        lifecycle.events().map { it.state } shouldContainExactly listOf(LifecycleState.STARTING, LifecycleState.RUNNING)
    }
}
