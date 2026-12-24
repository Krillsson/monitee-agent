package com.krillsson.sysapi.graphql

import com.krillsson.sysapi.config.GraphQlConfiguration
import graphql.ExecutionInput
import graphql.GraphQL
import graphql.execution.instrumentation.ChainedInstrumentation
import graphql.schema.Coercing
import graphql.schema.GraphQLScalarType
import graphql.schema.GraphQLSchema
import graphql.schema.idl.MockedWiringFactory
import graphql.schema.idl.RuntimeWiring
import graphql.schema.idl.ScalarWiringEnvironment
import graphql.schema.idl.SchemaGenerator
import graphql.schema.idl.SchemaParser
import graphql.schema.idl.TypeDefinitionRegistry
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import java.io.File

class QueryLimitsTest {

    companion object {
        private val schema: GraphQLSchema by lazy {
            val registry = TypeDefinitionRegistry()
            PathMatchingResourcePatternResolver(QueryLimitsTest::class.java.classLoader)
                .getResources("classpath*:graphql/*.graphqls")
                .forEach { registry.merge(SchemaParser().parse(it.inputStream.bufferedReader().readText())) }
            val wiring = RuntimeWiring.newRuntimeWiring().wiringFactory(PassThroughScalarsWiringFactory()).build()
            SchemaGenerator().makeExecutableSchema(registry, wiring)
        }

        @JvmStatic
        fun sampleOperations(): List<Array<String>> = File("src/dist/sample-queries").listFiles()!!
            .sorted()
            .flatMap { file ->
                val document = graphql.parser.Parser.parse(file.readText())
                document.definitions
                    .filterIsInstance<graphql.language.OperationDefinition>()
                    .mapNotNull { it.name }
                    .map { arrayOf(file.name, it) }
            }
    }

    private fun limitErrors(query: String, config: GraphQlConfiguration, operationName: String? = null): List<String> {
        val graphQl = GraphQL.newGraphQL(schema).instrumentation(ChainedInstrumentation(queryLimits(config))).build()
        val result = graphQl.execute(ExecutionInput.newExecutionInput(query).operationName(operationName).build())
        return result.errors.map { it.message }.filter { it.startsWith("maximum query") }
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("sampleOperations")
    fun `lets the sample queries through with the default limits`(file: String, operationName: String) {
        // Given
        val query = File("src/dist/sample-queries", file).readText()

        // When
        val errors = limitErrors(query, GraphQlConfiguration(), operationName)

        // Then
        errors.shouldBeEmpty()
    }

    @Test
    fun `refuses a query nested deeper than the depth limit`() {
        // Given
        val query = "{ system { operatingSystem { versionInfo { version } } } }"

        // When
        val errors = limitErrors(query, GraphQlConfiguration(maxQueryDepth = 3))

        // Then
        errors shouldContain "maximum query depth exceeded 4 > 3"
    }

    @Test
    fun `refuses a query that aliases one field more times than the complexity limit allows`() {
        // Given
        val query = (1..600).joinToString(" ", "{ ", " }") { "a$it: meta { version }" }

        // When
        val errors = limitErrors(query, GraphQlConfiguration())

        // Then
        errors shouldContain "maximum query complexity exceeded 1200 > 1000"
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    private class PassThroughScalarsWiringFactory : MockedWiringFactory() {
        override fun getScalar(environment: ScalarWiringEnvironment): GraphQLScalarType = GraphQLScalarType.newScalar()
            .name(environment.scalarTypeDefinition.name)
            .coercing(object : Coercing<Any, Any> {
                override fun serialize(dataFetcherResult: Any): Any = dataFetcherResult
                override fun parseValue(input: Any): Any = input
                override fun parseLiteral(input: Any): Any = input
            })
            .build()
    }
}
