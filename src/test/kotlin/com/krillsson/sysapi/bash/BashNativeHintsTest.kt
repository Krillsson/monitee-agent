package com.krillsson.sysapi.bash

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.aot.hint.BindingReflectionHintsRegistrar
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates
import org.springframework.core.annotation.AnnotatedElementUtils

class BashNativeHintsTest {

    @ParameterizedTest
    @ValueSource(
        classes = [
            SmartCtl.Output::class,
            SmartCtl.Output.AtaSmartAttributes::class,
            SmartCtl.Output.AtaSmartAttributes.Table::class,
            SmartCtl.Output.AtaSmartAttributes.Table.Flags::class,
            SmartCtl.Output.AtaSmartAttributes.Table.Raw::class,
            SmartCtl.Output.NvmeSmartHealthLog::class,
            SmartCtl.Output.PowerOnTime::class,
            SmartCtl.Output.Temperature::class,
            SystemCtl.ListServicesOutput::class,
            SystemCtl.ListServicesOutput.Item::class,
            JournalCtl.JournalForServiceOutput.Line::class
        ]
    )
    fun `lets Jackson construct the command output on native images`(type: Class<*>) {
        // Given
        val hints = boundHints()

        // When
        val registered = type.declaredConstructors.all { constructor ->
            RuntimeHintsPredicates.reflection().onConstructor(constructor).invoke().test(hints)
        }

        // Then
        registered shouldBe true
    }

    @ParameterizedTest
    @ValueSource(
        classes = [
            SmartCtl.Output.AtaSmartAttributes.Table.Raw::class,
            SystemCtl.ListServicesOutput.Item::class,
            JournalCtl.JournalForServiceOutput.Line::class
        ]
    )
    fun `registers the class enclosing a nested output type so Kotlin reflection can resolve it on native images`(type: Class<*>) {
        // Given
        val hints = boundHints()

        // When
        val registered = RuntimeHintsPredicates.reflection().onType(type.enclosingClass).test(hints)

        // Then
        registered shouldBe true
    }

    private fun boundHints(): RuntimeHints {
        val hints = RuntimeHints()
        val classes = AnnotatedElementUtils.findMergedAnnotation(
            BashNativeHints::class.java,
            RegisterReflectionForBinding::class.java
        )!!.classes.map { it.java }
        BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(), *classes.toTypedArray())
        return hints
    }
}
