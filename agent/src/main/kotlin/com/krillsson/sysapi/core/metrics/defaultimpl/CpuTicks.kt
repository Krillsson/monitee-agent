package com.krillsson.sysapi.core.metrics.defaultimpl

import oshi.hardware.CentralProcessor.TickType

fun LongArray.ioWaitFractionSince(previous: LongArray): Double {
    val elapsed = sum() - previous.sum()
    val ioWait = this[TickType.IOWAIT.index] - previous[TickType.IOWAIT.index]
    return when {
        elapsed <= 0 -> 0.0
        else -> ioWait.toDouble() / elapsed
    }
}
