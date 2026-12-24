package com.krillsson.sysapi.softwareupdates.unraid

import com.fasterxml.jackson.databind.ObjectMapper
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

data class UnraidRelease(
    val version: String,
    val isNewer: Boolean,
    val releaseNotesUrl: String?
)

@Component
class UnraidUpdateClient(
    private val mapper: ObjectMapper,
    private val releasesUrl: HttpUrl = "https://releases.unraid.net/os".toHttpUrl()
) {
    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun latestRelease(installedVersion: String): Result<UnraidRelease> = runCatching {
        val url = releasesUrl.newBuilder()
            .addQueryParameter("branch", "stable")
            .addQueryParameter("current_version", installedVersion)
            .build()
        val json = mapper.readTree(fetch(url))
        val version = json.path("version").asText("")
        require(version.isNotBlank()) { json.path("error").asText("releases.unraid.net answered without a version") }
        UnraidRelease(
            version = version,
            isNewer = json.path("isNewer").asBoolean(false),
            releaseNotesUrl = json.path("changelogPretty").asText("").takeIf { it.isNotBlank() }
        )
    }

    fun pluginFile(pluginUrl: String): Result<String> = runCatching {
        val url = requireNotNull(pluginUrl.toHttpUrlOrNull()) { "$pluginUrl is not an http(s) URL" }
        fetch(url)
    }

    private fun fetch(url: HttpUrl): String = client.newCall(Request.Builder().url(url).build()).execute().use { response ->
        check(response.isSuccessful) { "${url.host} answered ${response.code}" }
        response.body?.string().orEmpty()
    }
}
