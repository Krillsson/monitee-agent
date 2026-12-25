package com.krillsson.sysapi.localapi

import com.krillsson.sysapi.BuildConfig
import com.krillsson.sysapi.pairing.PairingPayload
import com.krillsson.sysapi.pairing.PairingPayloadFactory
import com.krillsson.sysapi.serverid.ServerIdService
import com.krillsson.sysapi.updatechecker.UpdateChecker
import com.krillsson.sysapi.workload.TestClock
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.time.Instant
import java.util.UUID

class LocalApiControllerTest {

    private val serverId = UUID.fromString("4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13")
    private val clock = TestClock(Instant.parse("2026-12-24T10:00:00Z"))
    private val lifecycle = AgentLifecycle(clock.clock)
    private val serverIdService: ServerIdService = mockk { every { serverId } returns this@LocalApiControllerTest.serverId }
    private val payload = PairingPayload(
        serverId = serverId,
        certificateFingerprint = null,
        name = "nas",
        local = listOf("192.168.1.10:8443"),
        remote = emptyList(),
        username = "monitee",
        password = "secret"
    )
    private val payloadFactory: PairingPayloadFactory = mockk { every { create() } returns payload }
    private val updateChecker: UpdateChecker = mockk { every { availableVersion } returns null }
    private val controller = LocalApiController(lifecycle, serverIdService, payloadFactory, updateChecker)

    @Test
    fun `serves the state the desktop app reads`() {
        // Given
        clock.advance(Duration.ofSeconds(9))
        lifecycle.onReady()

        // When
        val json = JsonMapper.builder().build().writeValueAsString(controller.lifecycle())

        // Then
        json shouldBe """{"version":"${BuildConfig.APP_VERSION}","serverId":"4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13","state":"RUNNING","since":"2026-12-24T10:00:09Z",""" +
            """"events":[{"timestamp":"2026-12-24T10:00:00Z","state":"STARTING"},{"timestamp":"2026-12-24T10:00:09Z","state":"RUNNING"}],"availableUpdate":null}"""
    }

    @Test
    fun `serves the release the update check found`() {
        // Given
        every { updateChecker.availableVersion } returns "0.53.0"

        // When
        val response = controller.lifecycle()

        // Then
        response.availableUpdate shouldBe "0.53.0"
    }

    @Test
    fun `serves the pairing uri the startup log prints`() {
        // When
        val json = JsonMapper.builder().build().writeValueAsString(controller.pairing())

        // Then
        json shouldBe """{"uri":"monitee://pair?v=1&id=4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13&n=nas&l=192.168.1.10:8443&u=monitee&p=secret"}"""
    }

    @Test
    fun `serves no pairing uri when there is no address to put in it`() {
        // Given
        every { payloadFactory.create() } returns payload.copy(local = emptyList())

        // When
        val response = controller.pairing()

        // Then
        response.uri shouldBe null
    }
}
