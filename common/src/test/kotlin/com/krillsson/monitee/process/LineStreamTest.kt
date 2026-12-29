package com.krillsson.monitee.process

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@EnabledOnOs(OS.LINUX, OS.MAC)
class LineStreamTest {

    @Test
    fun `hands over each line the program prints without a shell interpreting the arguments`() {
        // Given
        val lines = mutableListOf<String>()

        // When
        val exitCode = LineStream(listOf("printf", "%s\\n%s\\n", "a;b", "c")).use { it.forEachLine(lines::add) }

        // Then
        lines shouldBe listOf("a;b", "c")
        exitCode shouldBe 0
    }

    @Test
    fun `reports the exit code once the program ends`() {
        // When
        val exitCode = LineStream(listOf("sh", "-c", "exit 4")).use { it.forEachLine {} }

        // Then
        exitCode shouldBe 4
    }

    @Test
    fun `stops a program that would otherwise run forever when closed`() {
        // Given
        val stream = LineStream(listOf("sh", "-c", "echo started; sleep 300; echo finished"))
        val started = CompletableFuture<Unit>()
        val finished = CompletableFuture.supplyAsync { stream.forEachLine { started.complete(Unit) } }
        started.get(5, TimeUnit.SECONDS)

        // When
        stream.close()

        // Then
        finished.get(5, TimeUnit.SECONDS) shouldBe 143
    }
}
