package com.krillsson.sysapi.graphql

import graphql.language.FieldDefinition
import graphql.language.ListType
import graphql.language.NonNullType
import graphql.language.ObjectTypeDefinition
import graphql.language.Type
import graphql.language.TypeName
import graphql.schema.idl.SchemaParser
import graphql.schema.idl.TypeDefinitionRegistry
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.config.BeanDefinition
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.core.type.filter.AnnotationTypeFilter
import org.springframework.graphql.data.method.annotation.Argument
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.stereotype.Controller
import org.springframework.util.ClassUtils
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import kotlin.reflect.full.findAnnotation
import kotlin.reflect.jvm.kotlinFunction

class SchemaKotlinTypesTest {

    private data class Mapping(val typeName: String, val field: String, val method: Method)

    private val schemaFields: Map<String, Map<String, FieldDefinition>> by lazy {
        val registry = TypeDefinitionRegistry()
        PathMatchingResourcePatternResolver(javaClass.classLoader).getResources("classpath*:graphql/*.graphqls")
            .map { it.inputStream.bufferedReader().readText() }
            .forEach { registry.merge(SchemaParser().parse(it)) }
        val extensions = registry.objectTypeExtensions().values.flatten()
        (registry.getTypes(ObjectTypeDefinition::class.java) + extensions)
            .groupBy { it.name }
            .mapValues { (_, types) -> types.flatMap { it.fieldDefinitions }.associateBy { it.name } }
    }

    private val mappings: List<Mapping> by lazy {
        val scanner = ClassPathScanningCandidateComponentProvider(false)
        scanner.addIncludeFilter(AnnotationTypeFilter(Controller::class.java))
        scanner.findCandidateComponents("com.krillsson.sysapi")
            .mapNotNull(BeanDefinition::getBeanClassName)
            .map { ClassUtils.forName(it, javaClass.classLoader) }
            .flatMap { controller ->
                val controllerTypeName = AnnotatedElementUtils.findMergedAnnotation(controller, SchemaMapping::class.java)?.typeName.orEmpty()
                controller.declaredMethods.mapNotNull { method ->
                    AnnotatedElementUtils.findMergedAnnotation(method, SchemaMapping::class.java)?.let { mapping ->
                        Mapping(mapping.typeName.ifBlank { controllerTypeName }, mapping.field.ifBlank { method.name }, method)
                    }
                }
            }
            .filter { schemaFields[it.typeName]?.containsKey(it.field) == true }
    }

    private val mappedFields: Set<Pair<String, String>> by lazy { mappings.map { it.typeName to it.field }.toSet() }

    private fun Type<*>.name(): String = when (this) {
        is NonNullType -> type.name()
        is ListType -> type.name()
        else -> (this as TypeName).name.orEmpty()
    }

    private fun schemaField(mapping: Mapping) = schemaFields.getValue(mapping.typeName).getValue(mapping.field)

    private fun Class<*>.isLong() = this == Long::class.javaPrimitiveType || this == Long::class.javaObjectType

    private fun Method.resolvedClass(): Class<*>? = when (val type = genericReturnType) {
        is Class<*> -> type
        is ParameterizedType -> type.actualTypeArguments.singleOrNull() as? Class<*>
        else -> null
    }

    private fun Class<*>.longProperties(): Set<String> = methods
        .filter { it.parameterCount == 0 && it.returnType.isLong() }
        .map { it.name.removePrefix("get").replaceFirstChar(Char::lowercaseChar) }
        .toSet()

    @Test
    fun `finds the controller mappings of the schema`() {
        // Given
        val mappings = mappings

        // When
        val queries = mappings.filter { it.typeName == "Query" }

        // Then
        queries.shouldNotBeEmpty()
    }

    @Test
    fun `only fields whose value cannot outgrow an Int are declared Int and resolved to a Long`() {
        // Given
        val longResolvers = mappings
            .filter { it.method.returnType.isLong() }
            .map { it.typeName to it.field }
        val longProperties = mappings
            .mapNotNull { mapping -> mapping.method.resolvedClass()?.let { schemaField(mapping).type.name() to it } }
            .filter { (typeName, _) -> typeName in schemaFields }
            .distinct()
            .flatMap { (typeName, type) -> type.longProperties().map { typeName to it } }
            .filter { it !in mappedFields }

        // When
        val intFields = (longResolvers + longProperties)
            .filter { (typeName, field) -> schemaFields.getValue(typeName)[field]?.type?.name() == "Int" }
            .map { (typeName, field) -> "$typeName.$field" }
            .sorted()

        // Then
        intFields shouldBe listOf("LogFile.count", "NetworkInterface.mtu")
    }

    @Test
    fun `every query argument a resolver cannot take as null is non-null in the schema`() {
        // Given
        val requiredArguments = mappings.filter { it.typeName == "Query" }.flatMap { mapping ->
            mapping.method.kotlinFunction?.parameters.orEmpty()
                .filter { !it.type.isMarkedNullable }
                .mapNotNull { parameter -> parameter.findAnnotation<Argument>()?.let { it.name.ifBlank { parameter.name.orEmpty() } } }
                .map { mapping to it }
        }

        // When
        val nullable = requiredArguments
            .filter { (mapping, argument) ->
                val definition = schemaField(mapping).inputValueDefinitions.firstOrNull { it.name == argument }
                definition != null && definition.type !is NonNullType && definition.defaultValue == null
            }
            .map { (mapping, argument) -> "${mapping.typeName}.${mapping.field}($argument)" }
            .sorted()

        // Then
        nullable shouldBe emptyList()
    }
}
