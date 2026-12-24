package com.krillsson.sysapi.localapi

import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.ContextClosedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Instant

enum class LifecycleState { STARTING, RUNNING, STOPPING }

data class LifecycleEvent(val timestamp: Instant, val state: LifecycleState)

@Component
class AgentLifecycle(private val clock: Clock) {

    private val events = mutableListOf(LifecycleEvent(clock.instant(), LifecycleState.STARTING))

    val current: LifecycleEvent
        get() = synchronized(events) { events.last() }

    fun events(): List<LifecycleEvent> = synchronized(events) { events.toList() }

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() = moveTo(LifecycleState.RUNNING)

    @EventListener(ContextClosedEvent::class)
    fun onClosing() = moveTo(LifecycleState.STOPPING)

    private fun moveTo(state: LifecycleState) {
        synchronized(events) {
            if (events.last().state < state) {
                events.add(LifecycleEvent(clock.instant(), state))
            }
        }
    }
}
