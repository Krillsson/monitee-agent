package com.krillsson.sysapi.core.monitoring.monitors

import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.monitoring.MonitorInput
import com.krillsson.sysapi.core.monitoring.MonitorMaxValueInput
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.toConditionalValue
import com.krillsson.sysapi.windows.services.WindowsService
import java.util.UUID

class WindowsServiceRunningMonitor(
    override val id: UUID,
    override val config: MonitorConfig<MonitoredValue.ConditionalValue>
) : Monitor<MonitoredValue.ConditionalValue>() {
    override val type: Type = Type.WINDOWS_SERVICE_RUNNING

    override fun canEvaluate(input: MonitorInput): Boolean = input.windowsServices != null

    override fun selectValue(event: MonitorInput): MonitoredValue.ConditionalValue? =
        event.windowsServices?.firstOrNull { it.name == config.monitoredItemId }
            ?.let { (it.state == WindowsService.State.RUNNING).toConditionalValue() }

    override fun maxValue(input: MonitorMaxValueInput): MonitoredValue.ConditionalValue = MonitoredValue.ConditionalValue(true)

    override fun isPastThreshold(value: MonitoredValue.ConditionalValue, threshold: MonitoredValue.ConditionalValue): Boolean =
        !value.value
}
