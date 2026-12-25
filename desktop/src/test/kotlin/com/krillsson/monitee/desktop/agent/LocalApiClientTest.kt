package com.krillsson.monitee.desktop.agent

import io.kotest.matchers.shouldBe
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class LocalApiClientTest {

    private val server = MockWebServer()

    private val lifecycleJson = """{"version":"0.52.0","serverId":"4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13","state":"RUNNING","since":"2026-12-24T10:00:09Z",""" +
        """"events":[{"timestamp":"2026-12-24T10:00:00Z","state":"STARTING"},{"timestamp":"2026-12-24T10:00:09Z","state":"RUNNING"}]}"""

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `reads the lifecycle the agent serves`() {
        // Given
        server.enqueue(MockResponse().setBody(lifecycleJson))
        val client = LocalApiClient(listOf(server.url("").toString().trimEnd('/')))

        // When
        val probe = client.lifecycle()

        // Then
        probe shouldBe AgentProbe.Reported(
            AgentLifecycle(
                version = "0.52.0",
                serverId = "4f1c2a9e-7b3d-4e8a-9c61-0d2f5b7a8e13",
                state = "RUNNING",
                since = "2026-12-24T10:00:09Z",
                events = listOf(LifecycleEvent("2026-12-24T10:00:00Z", "STARTING"), LifecycleEvent("2026-12-24T10:00:09Z", "RUNNING"))
            )
        )
    }

    @Test
    fun `reads the release the agent offers`() {
        // Given
        server.enqueue(MockResponse().setBody(lifecycleJson.dropLast(1) + ""","availableUpdate":"0.53.0"}"""))
        val client = LocalApiClient(listOf(server.url("").toString().trimEnd('/')))

        // When
        val probe = client.lifecycle()

        // Then
        (probe as AgentProbe.Reported).lifecycle.availableUpdate shouldBe "0.53.0"
    }

    @Test
    fun `tries the next address when the first one does not answer`() {
        // Given
        server.enqueue(MockResponse().setBody(lifecycleJson))
        val client = LocalApiClient(listOf("http://127.0.0.1:1", server.url("").toString().trimEnd('/')))

        // When
        val probe = client.lifecycle()

        // Then
        (probe as AgentProbe.Reported).lifecycle.state shouldBe "RUNNING"
    }

    @Test
    fun `reports an agent that refuses the request as unreachable`() {
        // Given
        server.enqueue(MockResponse().setResponseCode(404))
        val client = LocalApiClient(listOf(server.url("").toString().trimEnd('/')))

        // When
        val probe = client.lifecycle()

        // Then
        probe shouldBe AgentProbe.Unreachable
    }

    @Test
    fun `reads the pairing uri and its absence`() {
        // Given
        server.enqueue(MockResponse().setBody("""{"uri":"monitee://pair?v=1"}"""))
        server.enqueue(MockResponse().setBody("""{"uri":null}"""))
        val client = LocalApiClient(listOf(server.url("").toString().trimEnd('/')))

        // When
        val uris = listOf(client.pairingUri(), client.pairingUri())

        // Then
        uris shouldBe listOf("monitee://pair?v=1", null)
    }
}
