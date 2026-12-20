package com.krillsson.sysapi

import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.annotation.ReflectiveRuntimeHintsRegistrar
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates
import org.springframework.beans.factory.config.BeanDefinition
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.util.ClassUtils

class NativeHintsTest {

    private val classLoader = javaClass.classLoader

    private val components: List<Class<*>> by lazy {
        ClassPathScanningCandidateComponentProvider(true)
            .findCandidateComponents("com.krillsson.sysapi")
            .mapNotNull(BeanDefinition::getBeanClassName)
            .map { ClassUtils.forName(it, classLoader) }
    }

    @Test
    fun `registers every type a hints class binds`() {
        // Given
        val hints = RuntimeHints()
        ReflectiveRuntimeHintsRegistrar().registerRuntimeHints(hints, *components.toTypedArray())
        val bound = components
            .mapNotNull { AnnotatedElementUtils.findMergedAnnotation(it, RegisterReflectionForBinding::class.java) }
            .flatMap { it.classes.toList() }
            .map { it.java }

        // When
        val unregistered = bound
            .filterNot { RuntimeHintsPredicates.reflection().onType(it).test(hints) }
            .map { it.name }

        // Then
        bound.shouldNotBeEmpty()
        unregistered shouldBe emptyList()
    }

    @Test
    fun `registers every constructor of a component with more than one`() {
        // Given
        val hints = RuntimeHints()
        ReflectiveRuntimeHintsRegistrar().registerRuntimeHints(hints, *components.toTypedArray())
        val withSeveralConstructors = components.filter { component ->
            component.declaredConstructors.count { !it.isSynthetic } > 1
        }

        // When
        val unregistered = withSeveralConstructors
            .flatMap { it.declaredConstructors.filterNot { constructor -> constructor.isSynthetic } }
            .filterNot { RuntimeHintsPredicates.reflection().onConstructor(it).test(hints) }
            .map { it.toString() }

        // Then
        withSeveralConstructors.shouldNotBeEmpty()
        unregistered shouldBe emptyList()
    }
}
