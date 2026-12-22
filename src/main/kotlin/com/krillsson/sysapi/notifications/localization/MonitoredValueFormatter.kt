package com.krillsson.sysapi.notifications.localization

import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.smart.HealthStatus
import com.krillsson.sysapi.storagepool.StoragePoolState
import org.springframework.stereotype.Component

@Component
class MonitoredValueFormatter(
    private val temperatureFormatter: TemperatureFormatter,
    private val byteFormatter: ByteFormatter,
) {
    fun format(value: MonitoredValue, type: Monitor.Type): String {
        return when (type) {
            Monitor.Type.CPU_LOAD -> formatPercent(
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.CPU_TEMP -> temperatureFormatter.format((value as MonitoredValue.NumericalValue).value.toInt())
            Monitor.Type.NETWORK_UP -> if ((value as MonitoredValue.ConditionalValue).value) "up" else "down"
            Monitor.Type.NETWORK_UPLOAD_RATE -> byteFormatter.formatNetworkRate((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.NETWORK_DOWNLOAD_RATE -> byteFormatter.formatNetworkRate((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.CONTAINER_RUNNING,
            Monitor.Type.WINDOWS_SERVICE_RUNNING,
            Monitor.Type.PROXMOX_GUEST_RUNNING,
            Monitor.Type.UNRAID_VM_RUNNING -> if ((value as MonitoredValue.ConditionalValue).value) "running" else "stopped"
            Monitor.Type.SECURITY_UPDATES_AVAILABLE,
            Monitor.Type.UPDATES_AVAILABLE,
            Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> if ((value as MonitoredValue.ConditionalValue).value) "installed" else "available"
            Monitor.Type.SYSTEMD_SERVICE_FAILED -> if ((value as MonitoredValue.ConditionalValue).value) "active" else "failed"
            Monitor.Type.CONTAINER_HEALTHY -> if ((value as MonitoredValue.ConditionalValue).value) "healthy" else "unhealthy"
            Monitor.Type.CPU_IOWAIT -> formatPercent(
                (value as MonitoredValue.FractionalValue).value
            )
            Monitor.Type.PROCESS_MEMORY_SPACE -> byteFormatter.format((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.PROCESS_CPU_LOAD -> formatPercent(
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.PROCESS_EXISTS -> if ((value as MonitoredValue.ConditionalValue).value) "exists" else "dead"
            Monitor.Type.CONNECTIVITY -> if ((value as MonitoredValue.ConditionalValue).value) "connected" else "disconnected"
            Monitor.Type.EXTERNAL_IP_CHANGED -> if ((value as MonitoredValue.ConditionalValue).value) "unchanged" else "changed"
            Monitor.Type.FILE_SYSTEM_SPACE -> byteFormatter.format((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.DISK_READ_RATE -> byteFormatter.format((value as MonitoredValue.NumericalValue).value) + "/s"
            Monitor.Type.DISK_WRITE_RATE -> byteFormatter.format((value as MonitoredValue.NumericalValue).value) + "/s"
            Monitor.Type.LOAD_AVERAGE_ONE_MINUTE -> String.format(
                "%.2f",
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES -> String.format(
                "%.2f",
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES -> String.format(
                "%.2f",
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.MEMORY_USED -> byteFormatter.format((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.CONTAINER_MEMORY_SPACE,
            Monitor.Type.PROXMOX_GUEST_MEMORY_USED -> byteFormatter.format((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.CONTAINER_CPU_LOAD,
            Monitor.Type.PROXMOX_GUEST_CPU_LOAD -> formatPercent(
                (value as MonitoredValue.FractionalValue).value
            )

            Monitor.Type.WEBSERVER_UP -> if ((value as MonitoredValue.ConditionalValue).value) "up" else "down"
            Monitor.Type.CHECK_LATENCY -> "${(value as MonitoredValue.NumericalValue).value}ms"
            Monitor.Type.CHECK_CERTIFICATE_EXPIRY -> formatDays((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.DISK_TEMPERATURE -> temperatureFormatter.format((value as MonitoredValue.NumericalValue).value.toInt())
            Monitor.Type.UPS_OPERATING_NORMALLY -> if ((value as MonitoredValue.ConditionalValue).value) "operating normally" else "not operating normally"
            Monitor.Type.UPS_LOAD_PERCENTAGE -> formatPercent(
                (value as MonitoredValue.NumericalValue).value.toFloat()
            )

            Monitor.Type.DISK_SMART_HEALTH -> {
                (value as MonitoredValue.EnumValue<HealthStatus>).value.name.lowercase()
            }

            Monitor.Type.STORAGE_POOL_HEALTH -> formatStoragePoolState((value as MonitoredValue.EnumValue<StoragePoolState>).value)

            Monitor.Type.UPS_LOAD_WATT -> "${(value as MonitoredValue.NumericalValue).value}W"
            Monitor.Type.GPU_VRAM_USAGE -> byteFormatter.format((value as MonitoredValue.NumericalValue).value)
            Monitor.Type.GPU_TEMPERATURE -> temperatureFormatter.format((value as MonitoredValue.NumericalValue).value.toInt())
            Monitor.Type.GPU_UTILIZATION -> formatPercent((value as MonitoredValue.FractionalValue).value)
            Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> if ((value as MonitoredValue.ConditionalValue).value) "up to date" else "outdated"
        }
    }

    private fun formatStoragePoolState(state: StoragePoolState): String {
        return when (state) {
            StoragePoolState.UNAVAIL -> "unavailable"
            else -> state.name.lowercase()
        }
    }

    private fun formatPercent(percent: Float): String {
        return String.format("%.0f%%", percent)
    }
}

fun formatDays(days: Long): String = if (days == 1L || days == -1L) "$days day" else "$days days"
