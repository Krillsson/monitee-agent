package com.krillsson.monitee.desktop.update

import io.kotest.matchers.shouldBe
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class GithubReleasesTest {

    private val server = MockWebServer()
    private val releases = GithubReleases(apiUrl = server.url("/repos/Krillsson/monitee-agent").toString().trimEnd('/'))
    private val payload = "installer".toByteArray()
    private val payloadDigest = "sha256:" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(payload))

    @AfterEach
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `reads the assets of the release for a tag`() {
        // Given
        server.enqueue(
            MockResponse().setBody(
                """{"tag_name":"0.53.0","html_url":"https://github.com/Krillsson/monitee-agent/releases/tag/0.53.0","draft":false,""" +
                    """"assets":[{"name":"sysapi_0.53.0.exe","size":1,"digest":"sha256:ab","browser_download_url":"https://github.com/Krillsson/monitee-agent/releases/download/0.53.0/sysapi_0.53.0.exe"}]}"""
            )
        )

        // When
        val release = releases.release(ReleaseVersion(0, 53, 0))

        // Then
        release shouldBe Release(
            tag = "0.53.0",
            pageUrl = "https://github.com/Krillsson/monitee-agent/releases/tag/0.53.0",
            assets = listOf(ReleaseAsset("sysapi_0.53.0.exe", "https://github.com/Krillsson/monitee-agent/releases/download/0.53.0/sysapi_0.53.0.exe", "sha256:ab"))
        )
        server.takeRequest().path shouldBe "/repos/Krillsson/monitee-agent/releases/tags/0.53.0"
    }

    @Test
    fun `finds no release GitHub does not know`() {
        // Given
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))

        // When
        val release = releases.release(ReleaseVersion(0, 53, 0))

        // Then
        release shouldBe null
    }

    @Test
    fun `keeps a download that matches its digest`(@TempDir directory: Path) {
        // Given
        server.enqueue(MockResponse().setBody(Buffer().write(payload)))
        val asset = ReleaseAsset("sysapi_0.53.0.exe", server.url("/sysapi_0.53.0.exe").toString(), payloadDigest)

        // When
        val file = releases.download(asset, directory)

        // Then
        file shouldBe directory.resolve("sysapi_0.53.0.exe")
        Files.readAllBytes(file!!).toList() shouldBe payload.toList()
    }

    @Test
    fun `throws away a download that does not match its digest`(@TempDir directory: Path) {
        // Given
        server.enqueue(MockResponse().setBody("tampered"))
        val asset = ReleaseAsset("sysapi_0.53.0.exe", server.url("/sysapi_0.53.0.exe").toString(), payloadDigest)

        // When
        val file = releases.download(asset, directory)

        // Then
        file shouldBe null
        Files.exists(directory.resolve("sysapi_0.53.0.exe")) shouldBe false
    }

    @Test
    fun `throws away a download that has no digest to check`(@TempDir directory: Path) {
        // Given
        server.enqueue(MockResponse().setBody(Buffer().write(payload)))
        val asset = ReleaseAsset("sysapi_0.53.0.exe", server.url("/sysapi_0.53.0.exe").toString(), null)

        // When
        val file = releases.download(asset, directory)

        // Then
        file shouldBe null
    }
}
