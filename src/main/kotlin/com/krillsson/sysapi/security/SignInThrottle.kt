package com.krillsson.sysapi.security

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

class SignInThrottle(
    private val clock: Clock,
    private val maxFailures: Int = 10,
    private val lockout: Duration = Duration.ofMinutes(5)
) {
    private data class Failures(val count: Int, val last: Instant)

    private val failures = ConcurrentHashMap<String, Failures>()

    fun isBlocked(address: String): Boolean {
        val entry = failures[address]
        return entry != null && entry.count >= maxFailures && !hasExpired(entry, clock.instant())
    }

    fun failed(address: String) {
        val now = clock.instant()
        failures.values.removeIf { hasExpired(it, now) }
        failures.merge(address, Failures(1, now)) { previous, _ -> Failures(previous.count + 1, now) }
    }

    fun succeeded(address: String) {
        failures.remove(address)
    }

    fun retryAfter(): Duration = lockout

    private fun hasExpired(entry: Failures, now: Instant) = !now.isBefore(entry.last.plus(lockout))
}
