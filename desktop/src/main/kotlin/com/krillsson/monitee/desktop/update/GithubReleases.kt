package com.krillsson.monitee.desktop.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Duration
import java.util.HexFormat

@Serializable
data class ReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val digest: String? = null
)

@Serializable
data class Release(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val pageUrl: String,
    val assets: List<ReleaseAsset> = emptyList()
)

class GithubReleases(
    private val apiUrl: String = API_URL,
    private val client: OkHttpClient = OkHttpClient.Builder().readTimeout(Duration.ofMinutes(2)).build()
) {

    private val json = Json { ignoreUnknownKeys = true }

    fun release(version: ReleaseVersion): Release? = try {
        val request = Request.Builder()
            .url("$apiUrl/releases/tags/$version")
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> response.body?.string()?.let { json.decodeFromString<Release>(it) }
                else -> null
            }
        }
    } catch (exception: IOException) {
        null
    } catch (exception: kotlinx.serialization.SerializationException) {
        null
    }

    fun download(asset: ReleaseAsset, directory: Path): Path? = try {
        val target = directory.resolve(asset.name)
        val sha256 = MessageDigest.getInstance("SHA-256")
        val saved = client.newCall(Request.Builder().url(asset.downloadUrl).build()).execute().use { response ->
            val body = response.body
            response.isSuccessful && body != null && DigestInputStream(body.byteStream(), sha256).use {
                Files.copy(it, target)
                true
            }
        }
        val digest = "sha256:" + HexFormat.of().formatHex(sha256.digest())
        when {
            saved && digest.equals(asset.digest, ignoreCase = true) -> target
            else -> {
                Files.deleteIfExists(target)
                null
            }
        }
    } catch (exception: IOException) {
        null
    }

    companion object {
        const val API_URL = "https://api.github.com/repos/Krillsson/monitee-agent"
        const val DOWNLOAD_URL = "https://github.com/Krillsson/monitee-agent/releases/download/"

        fun pageOf(version: ReleaseVersion) = "https://github.com/Krillsson/monitee-agent/releases/tag/$version"
    }
}
