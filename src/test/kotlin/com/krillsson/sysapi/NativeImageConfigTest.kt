package com.krillsson.sysapi

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class NativeImageConfigTest {

    @ParameterizedTest
    @ValueSource(
        strings = [
            "jni-config.json",
            "predefined-classes-config.json",
            "proxy-config.json",
            "reflect-config.json",
            "resource-config.json",
            "serialization-config.json"
        ]
    )
    fun `parses the checked in native image configuration`(file: String) {
        // Given
        val resource = javaClass.classLoader.getResourceAsStream("META-INF/native-image/com.krillsson/sysapi/$file")!!

        // When
        val config = resource.use { ObjectMapper().readTree(it) }

        // Then
        config.isContainerNode shouldBe true
    }
}
