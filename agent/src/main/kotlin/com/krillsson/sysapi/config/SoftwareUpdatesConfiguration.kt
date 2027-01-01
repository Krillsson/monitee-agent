package com.krillsson.sysapi.config

data class SoftwareUpdatesConfiguration(
    val enabled: Boolean = true,
    val checkIntervalHours: Long = 24
)
