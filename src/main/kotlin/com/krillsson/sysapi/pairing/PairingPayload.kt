package com.krillsson.sysapi.pairing

import java.util.UUID

data class PairingPayload(
    val serverId: UUID,
    val certificateFingerprint: String?,
    val name: String,
    val local: List<String>,
    val remote: List<String>,
    val username: String,
    val password: String
) {
    val hasEndpoints: Boolean
        get() = local.isNotEmpty() || remote.isNotEmpty()

    fun toUri(): String = parameters().joinToString("&", prefix = "monitee://pair?") { (key, value) ->
        "$key=${percentEncode(value)}"
    }

    fun fitting(maxBytes: Int = MAX_BYTES): PairingPayload = when {
        local.size <= 1 || toUri().toByteArray().size <= maxBytes -> this
        else -> copy(local = local.dropLast(1)).fitting(maxBytes)
    }

    private fun parameters(): List<Pair<String, String>> = listOfNotNull(
        "v" to VERSION.toString(),
        "id" to serverId.toString(),
        certificateFingerprint?.let { "fp" to it },
        name.takeIf { it.isNotBlank() }?.let { "n" to it.take(MAX_NAME_LENGTH) }
    ) + local.map { "l" to it } + remote.map { "r" to it } + listOf("u" to username, "p" to password)

    companion object {
        const val VERSION = 1
        const val MAX_BYTES = 230
        private const val MAX_NAME_LENGTH = 32
        private val UNENCODED = ('A'..'Z') + ('a'..'z') + ('0'..'9') + listOf('-', '.', '_', '~', ':', '/')

        fun percentEncode(value: String): String = value.toByteArray(Charsets.UTF_8).joinToString("") { byte ->
            val code = byte.toInt() and 0xFF
            when (code.toChar()) {
                in UNENCODED -> code.toChar().toString()
                else -> "%%%02X".format(code)
            }
        }
    }
}
