package com.krillsson.monitee.desktop.agent

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.Duration
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

class LocalApiClient(
    private val baseUrls: List<String> = DEFAULT_BASE_URLS,
    private val client: OkHttpClient = loopbackClient()
) {

    private val json = Json { ignoreUnknownKeys = true }

    fun lifecycle(): AgentProbe {
        val body = firstAnswer("/local/lifecycle")
        return when (body) {
            null -> AgentProbe.Unreachable
            else -> runCatching { AgentProbe.Reported(json.decodeFromString<AgentLifecycle>(body)) }
                .getOrDefault(AgentProbe.Unreachable)
        }
    }

    fun pairingUri(): String? =
        firstAnswer("/local/pairing")?.let { runCatching { json.decodeFromString<Pairing>(it).uri }.getOrNull() }

    private fun firstAnswer(path: String): String? =
        baseUrls.asSequence().mapNotNull { get(it + path) }.firstOrNull()

    private fun get(url: String): String? = try {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    } catch (exception: IOException) {
        null
    }

    companion object {
        val DEFAULT_BASE_URLS = listOf("https://127.0.0.1:8443", "http://127.0.0.1:8080")

        fun loopbackClient(): OkHttpClient {
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), SecureRandom()) }
            return OkHttpClient.Builder()
                .sslSocketFactory(sslContext.socketFactory, trustAll)
                .hostnameVerifier { _, _ -> true }
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(5))
                .build()
        }
    }
}
