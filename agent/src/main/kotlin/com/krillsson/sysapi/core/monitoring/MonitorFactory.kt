package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.core.monitoring.monitors.*
import com.krillsson.sysapi.smart.HealthStatus
import com.krillsson.sysapi.storagepool.StoragePoolState
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.*

@Component
class MonitorFactory(private val clock: Clock) {
    @Suppress("UNCHECKED_CAST")
    fun createMonitor(type: Monitor.Type, id: UUID, config: MonitorConfig<MonitoredValue>): Monitor<MonitoredValue> {
        return when (type) {
            Monitor.Type.CPU_LOAD -> CpuMonitor(id, config as MonitorConfig<MonitoredValue.FractionalValue>)
            Monitor.Type.CPU_TEMP -> CpuTemperatureMonitor(id, config as MonitorConfig<MonitoredValue.NumericalValue>)
            Monitor.Type.MEMORY_USED -> MemoryUsedMonitor(id, config as MonitorConfig<MonitoredValue.NumericalValue>)
            Monitor.Type.NETWORK_UP -> NetworkUpMonitor(id, config as MonitorConfig<MonitoredValue.ConditionalValue>)
            Monitor.Type.CONTAINER_RUNNING -> ContainerRunningMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.PROCESS_MEMORY_SPACE -> ProcessMemoryMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.PROCESS_CPU_LOAD -> ProcessCpuMonitor(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.PROCESS_EXISTS -> ProcessExistsMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.CONNECTIVITY -> ConnectivityMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.EXTERNAL_IP_CHANGED -> ExternalIpChangedMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>,
                clock
            )

            Monitor.Type.NETWORK_UPLOAD_RATE -> NetworkUploadRateMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.NETWORK_DOWNLOAD_RATE -> NetworkDownloadRateMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.FILE_SYSTEM_SPACE -> FileSystemSpaceMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.DISK_READ_RATE -> DiskReadRateMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.DISK_WRITE_RATE -> DiskWriteRateMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.LOAD_AVERAGE_ONE_MINUTE -> LoadAverageMonitorOneMinute(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES -> LoadAverageMonitorFiveMinutes(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES -> LoadAverageMonitorFifteenMinutes(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.CONTAINER_MEMORY_SPACE -> ContainerMemoryMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.CONTAINER_CPU_LOAD -> ContainerCpuMonitor(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> ContainerUpdateAvailableMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.WEBSERVER_UP -> WebServerUpMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.CHECK_LATENCY -> CheckLatencyMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.CHECK_CERTIFICATE_EXPIRY -> CheckCertificateExpiryMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.DISK_TEMPERATURE -> DiskTemperatureMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.UPS_OPERATING_NORMALLY -> UpsOperatingNormallyMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.UPS_LOAD_PERCENTAGE -> UpsLoadPercentageMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.UPS_LOAD_WATT -> UpsLoadWattMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.DISK_SMART_HEALTH -> DiskSmartHealthMonitor(
                id,
                config as MonitorConfig<MonitoredValue.EnumValue<HealthStatus>>
            )

            Monitor.Type.STORAGE_POOL_HEALTH -> StoragePoolHealthMonitor(
                id,
                config as MonitorConfig<MonitoredValue.EnumValue<StoragePoolState>>
            )

            Monitor.Type.GPU_VRAM_USAGE -> GpuVramUsageMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.GPU_TEMPERATURE -> GpuTemperatureMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.GPU_UTILIZATION -> GpuUtilizationMonitor(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.PROXMOX_GUEST_RUNNING -> ProxmoxGuestRunningMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.PROXMOX_GUEST_CPU_LOAD -> ProxmoxGuestCpuMonitor(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.PROXMOX_GUEST_MEMORY_USED -> ProxmoxGuestMemoryMonitor(
                id,
                config as MonitorConfig<MonitoredValue.NumericalValue>
            )

            Monitor.Type.UPDATES_AVAILABLE -> UpdatesAvailableMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> OperatingSystemUpdateAvailableMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.SYSTEMD_SERVICE_FAILED -> SystemdServiceFailedMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.WINDOWS_SERVICE_RUNNING -> WindowsServiceRunningMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.CONTAINER_HEALTHY -> ContainerHealthyMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.CPU_IOWAIT -> CpuIoWaitMonitor(
                id,
                config as MonitorConfig<MonitoredValue.FractionalValue>
            )

            Monitor.Type.SECURITY_UPDATES_AVAILABLE -> SecurityUpdatesAvailableMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )

            Monitor.Type.UNRAID_VM_RUNNING -> UnraidVmRunningMonitor(
                id,
                config as MonitorConfig<MonitoredValue.ConditionalValue>
            )
        }
    }
}