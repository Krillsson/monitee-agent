package com.krillsson.sysapi.core.connectivity

import com.krillsson.sysapi.config.ConnectivityCheckConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class ConnectivityCheckServiceTest {

    private fun service(enabled: Boolean) = ConnectivityCheckService(
        externalIpAddressService = mockk(),
        repository = mockk(),
        yamlConfigFile = mockk<YAMLConfigFile> {
            every { connectivityCheck } returns ConnectivityCheckConfiguration(enabled = enabled, address = "https://example.com")
        }
    )

    @Test
    fun `reports connectivity as unknown until the first check has completed`() {
        // Given
        val service = service(enabled = true)

        // When
        val connectivity = service.getConnectivity()

        // Then
        connectivity.connected shouldBe null
    }

    @Test
    fun `keeps connectivity unknown when the check is disabled`() {
        // Given
        val service = service(enabled = false)

        // When
        service.run()

        // Then
        service.getConnectivity().connected shouldBe null
    }

    @Test
    fun `finds a concrete local address without a dns lookup or a connection`() {
        // Given
        val service = service(enabled = true)

        // When
        val address = service.findLocalIp()

        // Then
        address.isAnyLocalAddress shouldBe false
    }
}
