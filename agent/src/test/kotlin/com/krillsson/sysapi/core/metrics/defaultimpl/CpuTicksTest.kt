package com.krillsson.sysapi.core.metrics.defaultimpl

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import oshi.hardware.CentralProcessor.TickType

class CpuTicksTest {

    private fun ticks(vararg byType: Pair<TickType, Long>): LongArray {
        val ticks = LongArray(TickType.entries.size)
        byType.forEach { (type, value) -> ticks[type.index] = value }
        return ticks
    }

    @Test
    fun `is the share of the elapsed ticks spent waiting for io`() {
        // Given
        val previous = ticks(TickType.USER to 100, TickType.IDLE to 800, TickType.IOWAIT to 100)
        val current = ticks(TickType.USER to 200, TickType.IDLE to 1400, TickType.IOWAIT to 400)

        // When
        val ioWait = current.ioWaitFractionSince(previous)

        // Then
        ioWait shouldBe 0.3
    }

    @Test
    fun `is zero when no ticks have elapsed`() {
        // Given
        val previous = ticks(TickType.IDLE to 800, TickType.IOWAIT to 100)

        // When
        val ioWait = previous.copyOf().ioWaitFractionSince(previous)

        // Then
        ioWait shouldBe 0.0
    }
}
