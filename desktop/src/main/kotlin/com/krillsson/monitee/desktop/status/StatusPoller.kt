package com.krillsson.monitee.desktop.status

import com.krillsson.monitee.desktop.agent.LocalApiClient
import com.krillsson.monitee.desktop.service.ServiceController
import com.krillsson.monitee.desktop.service.ServiceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration

class StatusPoller(
    private val controller: ServiceController,
    private val client: LocalApiClient,
    private val clock: Clock = Clock.systemUTC(),
    private val tracker: StatusTracker = StatusTracker()
) {

    private val mutableStatus = MutableStateFlow(AgentStatus(DisplayStatus.UNKNOWN, ServiceState.Unknown("Checking"), null, null))
    private val wakeUp = Channel<Unit>(Channel.CONFLATED)

    val status: StateFlow<AgentStatus> = mutableStatus.asStateFlow()

    suspend fun run(interval: () -> Duration) {
        while (true) {
            mutableStatus.value = withContext(Dispatchers.IO) {
                tracker.observe(controller.state(), client.lifecycle(), clock.instant())
            }
            withTimeoutOrNull(interval().toMillis()) { wakeUp.receive() }
        }
    }

    fun refreshNow() {
        wakeUp.trySend(Unit)
    }
}
