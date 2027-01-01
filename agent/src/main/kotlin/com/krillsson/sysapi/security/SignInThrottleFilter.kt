package com.krillsson.sysapi.security

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationTrustResolverImpl
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.OncePerRequestFilter

class SignInThrottleFilter(private val throttle: SignInThrottle) : OncePerRequestFilter() {

    private val trustResolver = AuthenticationTrustResolverImpl()

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, filterChain: FilterChain) {
        val address = request.remoteAddr
        val hasCredentials = request.getHeader(HttpHeaders.AUTHORIZATION) != null
        when {
            hasCredentials && throttle.isBlocked(address) -> {
                response.status = HttpStatus.TOO_MANY_REQUESTS.value()
                response.setHeader(HttpHeaders.RETRY_AFTER, throttle.retryAfter().seconds.toString())
            }

            hasCredentials -> {
                filterChain.doFilter(request, response)
                record(address, response)
            }

            else -> filterChain.doFilter(request, response)
        }
    }

    private fun record(address: String, response: HttpServletResponse) {
        when {
            response.status == HttpStatus.UNAUTHORIZED.value() -> throttle.failed(address)
            trustResolver.isAuthenticated(SecurityContextHolder.getContext().authentication) -> throttle.succeeded(address)
        }
    }
}
