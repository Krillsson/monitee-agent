package com.krillsson.sysapi.softwareupdates.unraid

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class UnraidUpdateClientTest {

    private val server = MockWebServer().apply { start() }
    private val client = UnraidUpdateClient(ObjectMapper(), server.url("/os"))

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `asks for the latest stable release for the installed version`() {
        // Given
        server.enqueue(
            MockResponse().setBody(
                """{"version":"7.4.1","name":"Unraid 7.4.1","isNewer":true,"changelogPretty":"https://docs.unraid.net/unraid-os/release-notes/7.4.1/"}"""
            )
        )

        // When
        val release = client.latestRelease("7.1.4")

        // Then
        release.getOrNull() shouldBe UnraidRelease("7.4.1", isNewer = true, releaseNotesUrl = "https://docs.unraid.net/unraid-os/release-notes/7.4.1/")
        val request = server.takeRequest()
        request.requestUrl?.queryParameter("branch") shouldBe "stable"
        request.requestUrl?.queryParameter("current_version") shouldBe "7.1.4"
    }

    @Test
    fun `fails on an answer without a version`() {
        // Given
        server.enqueue(MockResponse().setBody("""{"error":"Unable to fetch release information"}"""))

        // When
        val release = client.latestRelease("7.1.4")

        // Then
        release.exceptionOrNull()?.message shouldBe "Unable to fetch release information"
    }

    @Test
    fun `fails on an unsuccessful response`() {
        // Given
        server.enqueue(MockResponse().setResponseCode(404))

        // When
        val plugin = client.pluginFile(server.url("/missing.plg").toString())

        // Then
        plugin.exceptionOrNull()?.message.orEmpty() shouldContain "404"
    }

    @Test
    fun `refuses a plugin url that is not http`() {
        // When
        val plugin = client.pluginFile("ftp://example.com/plugin.plg")

        // Then
        plugin.isFailure shouldBe true
        server.requestCount shouldBe 0
    }
}
