package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitorMaxValueInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.toConditionalValue
import java.util.UUID

class SystemdServiceFailedMonitor(
    override val id: UUID,
    override val config: MonitorConfig<MonitoredValue.ConditionalValue>
) : Monitor<MonitoredValue.ConditionalValue>() {
    override val type: Type = Type.SYSTEMD_SERVICE_FAILED

    companion object {
        fun SystemCtl.ListServicesOutput.Item.hasNotFailed() = active != "failed"
    }

    override fun canEvaluate(input: MonitorInput): Boolean = input.systemdServices != null

    override fun selectValue(event: MonitorInput): MonitoredValue.ConditionalValue? =
        event.systemdServices?.firstOrNull { it.unit == config.monitoredItemId }?.hasNotFailed()?.toConditionalValue()

    override fun maxValue(input: MonitorMaxValueInput): MonitoredValue.ConditionalValue = MonitoredValue.ConditionalValue(true)

    override fun isPastThreshold(value: MonitoredValue.ConditionalValue, threshold: MonitoredValue.ConditionalValue): Boolean =
        !value.value
}
