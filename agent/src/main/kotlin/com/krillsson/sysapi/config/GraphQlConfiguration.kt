package com.krillsson.sysapi.config

data class GraphQlConfiguration(
    val instrumentation: Boolean = false,
    val maxQueryDepth: Int = 20,
    val maxQueryComplexity: Int = 1000
)
