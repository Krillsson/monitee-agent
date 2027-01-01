package com.krillsson.sysapi.security

import com.krillsson.sysapi.workload.TestClock
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration

class SignInThrottleTest {

    private val clock = TestClock()
    private val throttle = SignInThrottle(clock.clock, maxFailures = 3, lockout = Duration.ofMinutes(5))

    private fun fail(address: String, times: Int) = repeat(times) { throttle.failed(address) }

    @ParameterizedTest
    @CsvSource("0, false", "2, false", "3, true", "4, true")
    fun `blocks an address once it reaches the failure limit`(failures: Int, blocked: Boolean) {
        // Given
        fail("10.0.0.1", failures)

        // When
        val result = throttle.isBlocked("10.0.0.1")

        // Then
        result shouldBe blocked
    }

    @Test
    fun `keeps other addresses unblocked`() {
        // Given
        fail("10.0.0.1", 3)

        // When
        val result = throttle.isBlocked("10.0.0.2")

        // Then
        result shouldBe false
    }

    @ParameterizedTest
    @CsvSource("4, true", "5, false")
    fun `lifts the block when the lockout has passed since the last failure`(minutes: Long, blocked: Boolean) {
        // Given
        fail("10.0.0.1", 3)
        clock.advance(Duration.ofMinutes(minutes))

        // When
        val result = throttle.isBlocked("10.0.0.1")

        // Then
        result shouldBe blocked
    }

    @Test
    fun `starts counting again after the lockout has passed`() {
        // Given
        fail("10.0.0.1", 3)
        clock.advance(Duration.ofMinutes(5))
        fail("10.0.0.1", 2)

        // When
        val result = throttle.isBlocked("10.0.0.1")

        // Then
        result shouldBe false
    }

    @Test
    fun `counts failures spread out over less than the lockout each`() {
        // Given
        repeat(3) {
            throttle.failed("10.0.0.1")
            clock.advance(Duration.ofMinutes(4))
        }

        // When
        val result = throttle.isBlocked("10.0.0.1")

        // Then
        result shouldBe true
    }

    @Test
    fun `a successful sign-in clears the failures`() {
        // Given
        fail("10.0.0.1", 2)
        throttle.succeeded("10.0.0.1")
        fail("10.0.0.1", 2)

        // When
        val result = throttle.isBlocked("10.0.0.1")

        // Then
        result shouldBe false
    }
}
