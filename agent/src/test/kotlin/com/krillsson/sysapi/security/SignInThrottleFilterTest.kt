package com.krillsson.sysapi.security

import com.krillsson.sysapi.workload.TestClock
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.authority.AuthorityUtils
import org.springframework.security.core.context.SecurityContextHolder
import java.time.Duration

class SignInThrottleFilterTest {

    private val throttle = SignInThrottle(TestClock().clock, maxFailures = 2, lockout = Duration.ofMinutes(5))
    private val filter = SignInThrottleFilter(throttle)

    private fun request(authorization: String?): HttpServletRequest = mockk(relaxed = true) {
        every { remoteAddr } returns "10.0.0.1"
        every { getHeader("Authorization") } returns authorization
        every { getAttribute(any()) } returns null
        every { dispatcherType } returns jakarta.servlet.DispatcherType.REQUEST
    }

    private val signedIn = UsernamePasswordAuthenticationToken.authenticated("user", null, AuthorityUtils.createAuthorityList("ROLE_USER"))
    private val anonymous = AnonymousAuthenticationToken("key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"))

    @AfterEach
    fun clearContext() {
        SecurityContextHolder.clearContext()
    }

    private fun send(authorization: String?, answerWith: Int, authentication: Authentication? = null): HttpServletResponse {
        var status = 200
        val response: HttpServletResponse = mockk(relaxed = true) {
            every { setStatus(any()) } answers { status = firstArg() }
            every { getStatus() } answers { status }
        }
        val chain = FilterChain { _, _ ->
            SecurityContextHolder.getContext().authentication = authentication
            status = answerWith
        }
        filter.doFilter(request(authorization), response, chain)
        return response
    }

    @Test
    fun `counts a rejected sign-in as a failure`() {
        // Given
        repeat(2) { send("Basic a", 401) }

        // When
        val blocked = throttle.isBlocked("10.0.0.1")

        // Then
        blocked shouldBe true
    }

    @Test
    fun `answers too many requests without checking the credentials while blocked`() {
        // Given
        repeat(2) { send("Basic a", 401) }

        // When
        val response = send("Basic b", 200)

        // Then
        response.status shouldBe 429
        verify { response.setHeader("Retry-After", "300") }
    }

    @Test
    fun `an accepted sign-in clears the failures`() {
        // Given
        send("Basic a", 401)
        send("Basic b", 200, signedIn)

        // When
        send("Basic a", 401)

        // Then
        throttle.isBlocked("10.0.0.1") shouldBe false
    }

    @Test
    fun `an answered request that did not sign in keeps the failures`() {
        // Given
        send("Basic a", 401)
        send("x", 200)

        // When
        send("Basic a", 401)

        // Then
        throttle.isBlocked("10.0.0.1") shouldBe true
    }

    @Test
    fun `an anonymous request keeps the failures`() {
        // Given
        send("Basic a", 401)
        send("x", 200, anonymous)

        // When
        send("Basic a", 401)

        // Then
        throttle.isBlocked("10.0.0.1") shouldBe true
    }

    @Test
    fun `leaves requests without credentials alone`() {
        // Given
        repeat(2) { send("Basic a", 401) }

        // When
        val response = send(null, 200)

        // Then
        response.status shouldBe 200
    }
}
