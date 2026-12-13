package com.krillsson.sysapi.smart

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.aot.hint.BindingReflectionHintsRegistrar
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates
import org.springframework.core.annotation.AnnotatedElementUtils

class SmartNativeHintsTest {

    @ParameterizedTest
    @CsvSource(
        "Hdd, getTemperatureCelsius",
        "Hdd, getReallocatedSectors",
        "SataSsd, getTemperatureCelsius",
        "SataSsd, getPercentageUsed",
        "SataSsd, getTotalWriteGiB",
        "Nvme, getPercentageUsed",
        "Nvme, getMediaErrors",
        "SmartAttribute, getNormalized"
    )
    fun `lets GraphQL read the SMART data of the concrete drive type on native images`(type: String, getter: String) {
        // Given
        val hints = boundHints()
        val types = listOf(
            SmartData.Hdd::class.java,
            SmartData.SataSsd::class.java,
            SmartData.Nvme::class.java,
            SmartData.SmartAttribute::class.java
        ).associateBy { it.simpleName }

        // When
        val registered = RuntimeHintsPredicates.reflection()
            .onMethod(types.getValue(type).getMethod(getter))
            .test(hints)

        // Then
        registered shouldBe true
    }

    private fun boundHints(): RuntimeHints {
        val hints = RuntimeHints()
        val classes = AnnotatedElementUtils.findMergedAnnotation(
            SmartNativeHints::class.java,
            RegisterReflectionForBinding::class.java
        )!!.classes.map { it.java }
        BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(), *classes.toTypedArray())
        return hints
    }
}
