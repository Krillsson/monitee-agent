package com.krillsson.sysapi.graphql

import com.krillsson.sysapi.config.GraphQlConfiguration
import graphql.analysis.MaxQueryComplexityInstrumentation
import graphql.analysis.MaxQueryDepthInstrumentation
import graphql.execution.instrumentation.Instrumentation

fun queryLimits(config: GraphQlConfiguration): List<Instrumentation> = listOf(
    MaxQueryDepthInstrumentation(config.maxQueryDepth),
    MaxQueryComplexityInstrumentation(config.maxQueryComplexity)
)
