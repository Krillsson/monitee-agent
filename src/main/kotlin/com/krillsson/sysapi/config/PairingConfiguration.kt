package com.krillsson.sysapi.config

data class PairingConfiguration(
    val printQrOnStartup: Boolean = true,
    val advertise: List<String> = emptyList(),
    val remote: List<String> = emptyList()
)
