package com.krillsson.sysapi.localapi

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import jakarta.servlet.DispatcherType
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.junit.jupiter.api.Test
import java.util.Collections

class LoopbackOnlyFilterTest {

    private val filter = LoopbackOnlyFilter()

    private fun request(path: String, remoteAddress: String): HttpServletRequest = mockk(relaxed = true) {
        every { requestURI } returns path
        every { remoteAddr } returns remoteAddress
        every { getHeader("Host") } returns "127.0.0.1:8443"
        every { headerNames } answers { Collections.enumeration(listOf("Host")) }
        every { getAttribute(any()) } returns null
        every { dispatcherType } returns DispatcherType.REQUEST
    }

    private fun send(request: HttpServletRequest): Pair<Int, Boolean> {
        var status = 200
        var passedOn = false
        val response: HttpServletResponse = mockk(relaxed = true) {
            every { setStatus(any()) } answers { status = firstArg() }
        }
        filter.doFilter(request, response, FilterChain { _, _ -> passedOn = true })
        return status to passedOn
    }

    @Test
    fun `passes a local request on`() {
        // When
        val (status, passedOn) = send(request("/local/lifecycle", "127.0.0.1"))

        // Then
        status shouldBe 200
        passedOn shouldBe true
    }

    @Test
    fun `answers not found to anyone else`() {
        // When
        val (status, passedOn) = send(request("/local/pairing", "192.168.1.20"))

        // Then
        status shouldBe 404
        passedOn shouldBe false
    }

    @Test
    fun `leaves other paths alone`() {
        // When
        val (_, passedOn) = send(request("/graphql", "192.168.1.20"))

        // Then
        passedOn shouldBe true
    }
}
