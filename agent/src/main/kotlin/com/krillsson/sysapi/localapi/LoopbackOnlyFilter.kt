package com.krillsson.sysapi.localapi

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.web.filter.OncePerRequestFilter

class LoopbackOnlyFilter : OncePerRequestFilter() {

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        !request.requestURI.startsWith(PATH_PREFIX)

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, filterChain: FilterChain) {
        val headerNames = request.headerNames.toList()
        when {
            LoopbackRequest.isAllowed(request.remoteAddr, request.getHeader(HttpHeaders.HOST), headerNames) ->
                filterChain.doFilter(request, response)

            else -> response.status = HttpStatus.NOT_FOUND.value()
        }
    }

    companion object {
        const val PATH_PREFIX = "/local/"
    }
}
