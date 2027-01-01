package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.domain.docker.State
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitorMaxValueInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.toConditionalValue
import java.util.UUID

class ContainerHealthyMonitor(
    override val id: UUID,
    override val config: MonitorConfig<MonitoredValue.ConditionalValue>
) : Monitor<MonitoredValue.ConditionalValue>() {
    override val type: Type = Type.CONTAINER_HEALTHY

    companion object {
        private const val UNHEALTHY = "unhealthy"

        fun Container.isHealthy() = state != State.RUNNING || health?.status != UNHEALTHY
    }

    override fun selectValue(event: MonitorInput): MonitoredValue.ConditionalValue? =
        event.containers?.firstOrNull { it.id.equals(config.monitoredItemId, ignoreCase = true) }?.isHealthy()?.toConditionalValue()

    override fun maxValue(input: MonitorMaxValueInput): MonitoredValue.ConditionalValue = MonitoredValue.ConditionalValue(true)

    override fun isPastThreshold(value: MonitoredValue.ConditionalValue, threshold: MonitoredValue.ConditionalValue): Boolean =
        !value.value
}
