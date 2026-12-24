package com.krillsson.monitee.desktop.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class ServiceActionsTest {

    @ParameterizedTest
    @MethodSource("states")
    fun `offers only the actions that make sense for the state`(state: ServiceState, expected: ServiceActions) {
        // When
        val actions = state.actions()

        // Then
        actions shouldBe expected
    }

    companion object {
        @JvmStatic
        fun states(): List<Array<Any>> = listOf(
            arrayOf(ServiceState.Stopped, ServiceActions(canStart = true, canStop = false, canRestart = false)),
            arrayOf(ServiceState.Running(), ServiceActions(canStart = false, canStop = true, canRestart = true)),
            arrayOf(ServiceState.Starting, ServiceActions(canStart = false, canStop = true, canRestart = true)),
            arrayOf(ServiceState.Failing("crashed"), ServiceActions(canStart = true, canStop = true, canRestart = true)),
            arrayOf(ServiceState.Stopping, ServiceActions(canStart = false, canStop = false, canRestart = false)),
            arrayOf(ServiceState.NotInstalled, ServiceActions(canStart = false, canStop = false, canRestart = false)),
            arrayOf(ServiceState.Unknown("no systemctl"), ServiceActions(canStart = false, canStop = false, canRestart = false))
        )
    }
}
