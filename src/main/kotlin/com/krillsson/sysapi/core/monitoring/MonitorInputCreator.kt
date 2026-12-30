package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.domain.cpu.CpuInfo
import com.krillsson.sysapi.core.domain.cpu.CpuLoad
import com.krillsson.sysapi.core.domain.disk.Disk
import com.krillsson.sysapi.core.domain.disk.DiskLoad
import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.domain.docker.ContainerMetrics
import com.krillsson.sysapi.core.domain.docker.ImageUpdateStatus
import com.krillsson.sysapi.core.domain.docker.State
import com.krillsson.sysapi.core.domain.filesystem.FileSystem
import com.krillsson.sysapi.core.domain.filesystem.FileSystemLoad
import com.krillsson.sysapi.core.domain.gpu.Gpu
import com.krillsson.sysapi.core.domain.gpu.GpuLoad
import com.krillsson.sysapi.core.domain.memory.MemoryLoad
import com.krillsson.sysapi.core.domain.network.Connectivity
import com.krillsson.sysapi.core.domain.network.NetworkInterface
import com.krillsson.sysapi.core.domain.network.NetworkInterfaceLoad
import com.krillsson.sysapi.core.domain.processes.Process
import com.krillsson.sysapi.core.domain.processes.ProcessSort
import com.krillsson.sysapi.core.domain.system.Platform
import com.krillsson.sysapi.core.domain.system.SystemLoad
import com.krillsson.sysapi.core.metrics.Metrics
import com.krillsson.sysapi.core.check.Check
import com.krillsson.sysapi.core.check.HttpCheck
import com.krillsson.sysapi.core.check.certificate
import com.krillsson.sysapi.core.monitoring.monitors.CheckCertificateExpiryMonitor
import com.krillsson.sysapi.core.monitoring.monitors.ContainerHealthyMonitor.Companion.isHealthy
import com.krillsson.sysapi.core.monitoring.monitors.SystemdServiceFailedMonitor.Companion.hasNotFailed
import com.krillsson.sysapi.core.check.CheckService
import com.krillsson.sysapi.core.check.CheckType
import com.krillsson.sysapi.docker.ContainerService
import com.krillsson.sysapi.docker.Status
import com.krillsson.sysapi.docker.updates.ContainerUpdateChecker
import com.krillsson.sysapi.notifications.localization.ByteFormatter
import com.krillsson.sysapi.proxmox.ProxmoxGuest
import com.krillsson.sysapi.proxmox.ProxmoxGuestStatus
import com.krillsson.sysapi.proxmox.ProxmoxService
import com.krillsson.sysapi.smart.HealthStatus
import com.krillsson.sysapi.softwareupdates.InstalledSoftwareService
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdate
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateService
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.storagepool.StoragePool
import com.krillsson.sysapi.storagepool.StoragePoolService
import com.krillsson.sysapi.unraid.UnraidVm
import com.krillsson.sysapi.unraid.UnraidVmService
import com.krillsson.sysapi.storagepool.StoragePoolState
import com.krillsson.sysapi.ups.UpsDevice
import com.krillsson.sysapi.ups.UpsService
import com.krillsson.sysapi.util.logger
import com.krillsson.sysapi.util.measureTimeMillis
import com.krillsson.sysapi.systemd.SystemDaemonManager
import com.krillsson.sysapi.windows.WindowsManager
import com.krillsson.sysapi.windows.services.WindowsService
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.*
import kotlin.jvm.optionals.getOrNull

@Component
class MonitorInputCreator(
    private val metrics: Metrics,
    private val containerService: ContainerService,
    private val checkService: CheckService,
    private val byteFormatter: ByteFormatter,
    private val upsService: UpsService,
    private val containerUpdateChecker: ContainerUpdateChecker,
    private val storagePoolService: StoragePoolService,
    private val proxmoxService: ProxmoxService,
    private val unraidVmService: UnraidVmService,
    private val installedSoftwareService: InstalledSoftwareService,
    private val operatingSystemUpdateService: OperatingSystemUpdateService,
    private val systemDaemonManager: SystemDaemonManager,
    private val windowsManager: WindowsManager,
    private val platform: Platform,
) {

    companion object {
        const val THEORETICAL_DRIVE_READ_SPEED_LIMIT_BYTES_PER_SECOND = 14_000L * 1024 * 1024
    }

    private val logger by logger()

    private val networkTypes = listOf(
        Monitor.Type.NETWORK_DOWNLOAD_RATE,
        Monitor.Type.NETWORK_UPLOAD_RATE,
        Monitor.Type.NETWORK_UP
    )
    private val diskTypes = listOf(
        Monitor.Type.DISK_READ_RATE,
        Monitor.Type.DISK_WRITE_RATE,
        Monitor.Type.DISK_TEMPERATURE,
        Monitor.Type.DISK_SMART_HEALTH,

        )
    private val fileSystemTypes = listOf(
        Monitor.Type.FILE_SYSTEM_SPACE
    )

    private val gpuTypes = listOf(
        Monitor.Type.GPU_VRAM_USAGE,
        Monitor.Type.GPU_TEMPERATURE,
        Monitor.Type.GPU_UTILIZATION
    )

    private val processesTypes = listOf(
        Monitor.Type.PROCESS_MEMORY_SPACE,
        Monitor.Type.PROCESS_CPU_LOAD,
        Monitor.Type.PROCESS_EXISTS
    )

    private val containerTypes = listOf<Monitor.Type>(
        Monitor.Type.CONTAINER_RUNNING,
        Monitor.Type.CONTAINER_HEALTHY
    )

    private val checkTypes = listOf<Monitor.Type>(
        Monitor.Type.WEBSERVER_UP,
        Monitor.Type.CHECK_LATENCY
    )

    private val containerStatisticsTypes = listOf<Monitor.Type>(
        Monitor.Type.CONTAINER_MEMORY_SPACE, Monitor.Type.CONTAINER_CPU_LOAD
    )

    private val containerUpdateTypes = listOf<Monitor.Type>(
        Monitor.Type.CONTAINER_UPDATE_AVAILABLE
    )

    private val softwareUpdateTypes = listOf(
        Monitor.Type.SECURITY_UPDATES_AVAILABLE,
        Monitor.Type.UPDATES_AVAILABLE
    )

    private val proxmoxGuestTypes = listOf(
        Monitor.Type.PROXMOX_GUEST_RUNNING,
        Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
        Monitor.Type.PROXMOX_GUEST_MEMORY_USED
    )

    private fun List<Monitor<*>>.idsSubset(types: List<Monitor.Type>) =
        filter { types.contains(it.type) }
            .mapNotNull { it.config.monitoredItemId }

    fun createMaxValueInput(): MonitorMaxValueInput {
        return MonitorMaxValueInput(
            cpuInfo = metrics.cpuMetrics().cpuInfo(),
            memory = metrics.memoryMetrics().memoryInfo(),
            fileSystems = metrics.fileSystemMetrics().fileSystems(),
            networkInterfaces = metrics.networkMetrics().allNetworkInterfaces(),
            upsDevices = upsService.upsDevices(),
            gpus = metrics.gpuMetrics().gpus(),
            checks = checkService.getAll(),
            proxmoxGuests = proxmoxService.guests(),
        )
    }

    fun createInput(
        activeTypes: List<Monitor<*>>,
    ): MonitorInput {
        val containerIds = activeTypes.idsSubset(containerTypes + containerStatisticsTypes + containerUpdateTypes)
        val containerStatisticsIds = activeTypes.idsSubset(containerStatisticsTypes)
        val nicLoads = if (activeTypes.any { networkTypes.contains(it.type) }) metrics.networkMetrics()
            .allNetworkInterfaceLoads() else emptyList()
        val diskLoads =
            if (activeTypes.any { diskTypes.contains(it.type) }) metrics.diskMetrics().diskLoads() else emptyList()
        val fileSystemLoads = if (activeTypes.any { fileSystemTypes.contains(it.type) }) metrics.fileSystemMetrics()
            .fileSystemLoads() else emptyList()
        val gpuLoads =
            if (activeTypes.any { gpuTypes.contains(it.type) }) metrics.gpuMetrics().gpuLoads() else emptyList()
        val processes = activeTypes.filter { processesTypes.contains(it.type) }.mapNotNull {
            it.config.monitoredItemId?.toInt()?.let { pid ->
                metrics.processesMetrics().getProcessByPid(pid).orElse(null)
            }
        }
        val checkResults = activeTypes.filter { checkTypes.contains(it.type) }.mapNotNull {
            checkService.latestResult(UUID.fromString(it.config.monitoredItemId))
        }
        val checkCertificateResults = activeTypes.filter { it.type == Monitor.Type.CHECK_CERTIFICATE_EXPIRY }.mapNotNull {
            checkService.latestResultWithCertificate(UUID.fromString(it.config.monitoredItemId))
        }

        val load = SystemLoad(
            uptime = metrics.cpuMetrics().uptime(),
            systemLoadAverage = metrics.cpuMetrics().cpuLoad().systemLoadAverage,
            cpuLoad = metrics.cpuMetrics().cpuLoad(),
            networkInterfaceLoads = nicLoads,
            connectivity = metrics.networkMetrics().connectivity(),
            diskLoads = diskLoads,
            fileSystemLoads = fileSystemLoads,
            memory = metrics.memoryMetrics().memoryLoad(),
            processes = processes,
            gpuLoads = gpuLoads,
            motherboardHealth = metrics.motherboardMetrics().motherboardHealth()
        )
        val containers = when {
            containerIds.isEmpty() || containerService.status != Status.Available -> null
            else -> containerService.containersWithIds(containerIds)
        }
        val containersStats = containerStatisticsIds.mapNotNull { id -> containerService.statsForContainer(id) }

        val containerImageUpdates = containerUpdateChecker.updatesForContainers(
            activeTypes.idsSubset(containerUpdateTypes)
        ).values.toList()

        val upsDeviceMetrics = upsService.upsDevices().map { it.metrics }
        val storagePools = storagePoolService.pools()
        val proxmoxGuests = if (activeTypes.any { proxmoxGuestTypes.contains(it.type) }) proxmoxService.snapshot()?.guests else null
        val unraidVms = if (activeTypes.any { it.type == Monitor.Type.UNRAID_VM_RUNNING }) unraidVmService.monitorableVms() else null
        val softwareUpdates = if (activeTypes.any { softwareUpdateTypes.contains(it.type) }) installedSoftwareService.listedUpdates() else null
        val operatingSystemUpdate = if (activeTypes.any { it.type == Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE }) operatingSystemUpdateService.checkedUpdate() else null
        val systemdServices = if (activeTypes.any { it.type == Monitor.Type.SYSTEMD_SERVICE_FAILED }) systemdServices() else null
        val windowsServices = if (activeTypes.any { it.type == Monitor.Type.WINDOWS_SERVICE_RUNNING }) windowsServices() else null
        return MonitorInput(
            load,
            containers,
            containersStats,
            containerImageUpdates,
            checkResults,
            upsDeviceMetrics,
            storagePools,
            checkCertificateResults,
            proxmoxGuests,
            unraidVms,
            softwareUpdates,
            operatingSystemUpdate,
            systemdServices,
            windowsServices
        )
    }

    private fun systemdServices(): List<SystemCtl.ListServicesOutput.Item>? = when (systemDaemonManager.status()) {
        SystemDaemonManager.Status.Available -> systemDaemonManager.services()
        else -> null
    }

    private fun windowsServices(): List<WindowsService>? = when {
        windowsManager.supportedBySystem() -> windowsManager.services()
        else -> null
    }

    fun getMonitorableItemForMonitor(monitor: Monitor<MonitoredValue>): MonitorableItem? {
        val (duration, item) = measureTimeMillis {
            when (monitor.type) {
                Monitor.Type.FILE_SYSTEM_SPACE -> {
                    val fileSystemLoad =
                        metrics.fileSystemMetrics().fileSystemLoads().first { it.id == monitor.config.monitoredItemId }
                    val fileSystem =
                        metrics.fileSystemMetrics().fileSystems().first { it.id == monitor.config.monitoredItemId }
                    createFileSystemSpaceMonitorableItem(fileSystem, fileSystemLoad)
                }

                Monitor.Type.DISK_READ_RATE -> {
                    val diskLoad = metrics.diskMetrics().diskLoads().first { it.name == monitor.config.monitoredItemId }
                    val disk = metrics.diskMetrics().disks().first { it.name == monitor.config.monitoredItemId }
                    createDiskReadRateMonitorableItem(disk, diskLoad)
                }

                Monitor.Type.DISK_TEMPERATURE -> {
                    val diskLoad = metrics.diskMetrics().diskLoads().first { it.name == monitor.config.monitoredItemId }
                    val disk = metrics.diskMetrics().disks().first { it.name == monitor.config.monitoredItemId }
                    createDiskTemperatureMonitorableItem(disk, diskLoad)
                }

                Monitor.Type.DISK_WRITE_RATE -> {
                    val diskLoad = metrics.diskMetrics().diskLoads().first { it.name == monitor.config.monitoredItemId }
                    val disk = metrics.diskMetrics().disks().first { it.name == monitor.config.monitoredItemId }
                    createDiskWriteRateMonitorableItem(disk, diskLoad)
                }

                Monitor.Type.NETWORK_UP -> {
                    val nicLoad =
                        metrics.networkMetrics().allNetworkInterfaceLoads()
                            .first { it.name == monitor.config.monitoredItemId }
                    val nic =
                        metrics.networkMetrics().allNetworkInterfaces()
                            .first { it.name == monitor.config.monitoredItemId }
                    createNetworkUpMonitorableItem(nic, nicLoad)
                }

                Monitor.Type.NETWORK_UPLOAD_RATE -> {
                    val nicLoad =
                        metrics.networkMetrics().allNetworkInterfaceLoads()
                            .first { it.name == monitor.config.monitoredItemId }
                    val nic =
                        metrics.networkMetrics().allNetworkInterfaces()
                            .first { it.name == monitor.config.monitoredItemId }
                    createNetworkUploadRateMonitorableItem(nic, nicLoad)
                }

                Monitor.Type.NETWORK_DOWNLOAD_RATE -> {
                    val nicLoad =
                        metrics.networkMetrics().allNetworkInterfaceLoads()
                            .first { it.name == monitor.config.monitoredItemId }
                    val nic =
                        metrics.networkMetrics().allNetworkInterfaces()
                            .first { it.name == monitor.config.monitoredItemId }
                    createNetworkDownloadRateMonitorableItem(nic, nicLoad)
                }

                Monitor.Type.CONTAINER_RUNNING -> {
                    val container =
                        requireNotNull(containerService.container(requireNotNull(monitor.config.monitoredItemId)))
                    createContainerRunningMonitorableItem(container)
                }

                Monitor.Type.CONTAINER_MEMORY_SPACE -> {
                    val container =
                        requireNotNull(containerService.container(requireNotNull(monitor.config.monitoredItemId)))
                    val containerStats =
                        requireNotNull(containerService.statsForContainer(requireNotNull(monitor.config.monitoredItemId)))
                    createContainerMemorySpaceMonitorableItem(containerStats, container)
                }

                Monitor.Type.CONTAINER_CPU_LOAD -> {
                    val container =
                        requireNotNull(containerService.container(requireNotNull(monitor.config.monitoredItemId)))
                    val containerStats =
                        requireNotNull(containerService.statsForContainer(requireNotNull(monitor.config.monitoredItemId)))
                    createContainerCpuLoadMonitorableItem(containerStats, container)
                }

                Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> {
                    val container =
                        requireNotNull(containerService.container(requireNotNull(monitor.config.monitoredItemId)))
                    createContainerUpdateAvailableMonitorableItem(container)
                }

                Monitor.Type.PROXMOX_GUEST_RUNNING,
                Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
                Monitor.Type.PROXMOX_GUEST_MEMORY_USED ->
                    proxmoxService.guest(requireNotNull(monitor.config.monitoredItemId))
                        ?.let { createProxmoxGuestMonitorableItem(it, monitor.type) }

                Monitor.Type.UNRAID_VM_RUNNING ->
                    unraidVmService.vm(requireNotNull(monitor.config.monitoredItemId))?.let { createUnraidVmMonitorableItem(it) }

                Monitor.Type.CONTAINER_HEALTHY ->
                    containerService.container(requireNotNull(monitor.config.monitoredItemId))?.let { createContainerHealthyMonitorableItem(it) }

                Monitor.Type.SYSTEMD_SERVICE_FAILED ->
                    systemdServices()?.firstOrNull { it.unit == monitor.config.monitoredItemId }?.let { createSystemdServiceFailedMonitorableItem(it) }

                Monitor.Type.WINDOWS_SERVICE_RUNNING ->
                    windowsServices()?.firstOrNull { it.name == monitor.config.monitoredItemId }?.let { createWindowsServiceRunningMonitorableItem(it) }

                Monitor.Type.PROCESS_MEMORY_SPACE -> {
                    metrics.processesMetrics().getProcessByPid(monitor.config.monitoredItemId?.toInt() ?: 0)
                        .getOrNull()?.let {
                            val memorySize = metrics.memoryMetrics().memoryInfo().totalBytes
                            createProcessMemorySpaceMonitorableItem(it, memorySize)

                        }
                }

                Monitor.Type.PROCESS_CPU_LOAD -> {
                    metrics.processesMetrics().getProcessByPid(monitor.config.monitoredItemId?.toInt() ?: 0)
                        .getOrNull()?.let { createProcessCpuLoadMonitorableItem(it) }
                }

                Monitor.Type.PROCESS_EXISTS -> {
                    metrics.processesMetrics().getProcessByPid(monitor.config.monitoredItemId?.toInt() ?: 0)
                        .getOrNull()?.let {
                            createProcessExistsMonitorableItem(it)
                        }
                }

                Monitor.Type.WEBSERVER_UP -> {
                    val check =
                        requireNotNull(checkService.getById(UUID.fromString(requireNotNull(monitor.config.monitoredItemId))))
                    createCheckUpMonitorableItem(check)
                }

                Monitor.Type.CHECK_LATENCY -> {
                    val check =
                        requireNotNull(checkService.getById(UUID.fromString(requireNotNull(monitor.config.monitoredItemId))))
                    createCheckLatencyMonitorableItem(check)
                }

                Monitor.Type.CHECK_CERTIFICATE_EXPIRY -> {
                    val check =
                        requireNotNull(checkService.getById(UUID.fromString(requireNotNull(monitor.config.monitoredItemId))))
                    createCheckCertificateExpiryMonitorableItem(check)
                }

                Monitor.Type.EXTERNAL_IP_CHANGED -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.SECURITY_UPDATES_AVAILABLE,
                Monitor.Type.UPDATES_AVAILABLE,
                Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> getMonitorableItemForType(monitor.type).firstOrNull()
                Monitor.Type.CPU_LOAD -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.CPU_IOWAIT -> getMonitorableItemForType(monitor.type).firstOrNull()
                Monitor.Type.LOAD_AVERAGE_ONE_MINUTE -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.CPU_TEMP -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.MEMORY_USED -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.CONNECTIVITY -> getMonitorableItemForType(monitor.type).first()
                Monitor.Type.UPS_OPERATING_NORMALLY -> {
                    val device = upsService.upsDevices().first { it.id == monitor.config.monitoredItemId }
                    createMonitorIsOperatingNormallyItem(device)
                }

                Monitor.Type.UPS_LOAD_PERCENTAGE -> {
                    val device = upsService.upsDevices().first { it.id == monitor.config.monitoredItemId }
                    createUpsLoadPercentageMonitoredItem(device)
                }

                Monitor.Type.DISK_SMART_HEALTH -> {
                    val diskLoad = metrics.diskMetrics().diskLoads().first { it.name == monitor.config.monitoredItemId }
                    val disk = metrics.diskMetrics().disks().first { it.name == monitor.config.monitoredItemId }
                    createDiskSmartHealthMonitorableItem(disk, diskLoad)
                }

                Monitor.Type.UPS_LOAD_WATT -> {
                    val device = upsService.upsDevices().first { it.id == monitor.config.monitoredItemId }
                    createUpsLoadWattMonitoredItem(device)
                }

                Monitor.Type.STORAGE_POOL_HEALTH -> {
                    val poolId = monitor.config.monitoredItemId.orEmpty()
                    when (val pool = storagePoolService.poolById(poolId)) {
                        null -> createUnavailableStoragePoolHealthMonitorableItem(poolId)
                        else -> createStoragePoolHealthMonitorableItem(pool)
                    }
                }

                Monitor.Type.GPU_VRAM_USAGE -> {
                    val gpuLoad = metrics.gpuMetrics().gpuLoads().first { it.id == monitor.config.monitoredItemId }
                    val gpu = metrics.gpuMetrics().gpus().first { it.id == monitor.config.monitoredItemId }
                    createGpuVramUsageMonitorableItem(gpu, gpuLoad)
                }

                Monitor.Type.GPU_TEMPERATURE -> {
                    val gpuLoad = metrics.gpuMetrics().gpuLoads().first { it.id == monitor.config.monitoredItemId }
                    val gpu = metrics.gpuMetrics().gpus().first { it.id == monitor.config.monitoredItemId }
                    createGpuTemperatureMonitorableItem(gpu, gpuLoad)
                }

                Monitor.Type.GPU_UTILIZATION -> {
                    val gpuLoad = metrics.gpuMetrics().gpuLoads().first { it.id == monitor.config.monitoredItemId }
                    val gpu = metrics.gpuMetrics().gpus().first { it.id == monitor.config.monitoredItemId }
                    createGpuUtilizationMonitorableItem(gpu, gpuLoad)
                }
            }
        }
        logger.debug(
            "Took {} to fetch monitorable item for monitor {}",
            "${duration.toInt()}ms",
            monitor
        )
        return item
    }

    fun getMonitorableItemForType(type: Monitor.Type): List<MonitorableItem> {
        return when (type) {
            Monitor.Type.LOAD_AVERAGE_ONE_MINUTE -> {
                val cpuInfo = metrics.cpuMetrics().cpuInfo()
                val cpuMetrics = metrics.cpuMetrics().cpuLoad()
                listOf(
                    monitorableItemLoadAverage(cpuInfo, cpuMetrics)
                )
            }

            Monitor.Type.CPU_LOAD -> {
                val cpuInfo = metrics.cpuMetrics().cpuInfo()
                val cpuMetrics = metrics.cpuMetrics().cpuLoad()
                listOf(
                    createCpuLoadMonitorableItem(cpuInfo, cpuMetrics)
                )
            }

            Monitor.Type.CPU_IOWAIT -> when (platform) {
                Platform.LINUX -> listOf(
                    createCpuIoWaitMonitorableItem(metrics.cpuMetrics().cpuInfo(), metrics.cpuMetrics().cpuLoad())
                )

                else -> emptyList()
            }

            Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES -> {
                val cpuInfo = metrics.cpuMetrics().cpuInfo()
                val cpuMetrics = metrics.cpuMetrics().cpuLoad()
                listOf(
                    createMonitorableLoadAverageFiveMinItem(cpuInfo, cpuMetrics)
                )
            }

            Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES -> {
                val cpuInfo = metrics.cpuMetrics().cpuInfo()
                val cpuMetrics = metrics.cpuMetrics().cpuLoad()
                listOf(
                    createMonitorableLoadAverageFifteenMinItem(cpuInfo, cpuMetrics)
                )
            }

            Monitor.Type.CPU_TEMP -> {
                val cpuInfo = metrics.cpuMetrics().cpuInfo()
                val cpuMetrics = metrics.cpuMetrics().cpuLoad()
                listOf(
                    createMonitorableCpuTempItem(cpuInfo, cpuMetrics)
                )
            }

            Monitor.Type.FILE_SYSTEM_SPACE -> {
                val fileSystemLoads = metrics.fileSystemMetrics().fileSystemLoads().associateBy { it.id }
                metrics.fileSystemMetrics().fileSystems().mapNotNull {
                    fileSystemLoads[it.id]?.let { load ->
                        createFileSystemSpaceMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.DISK_READ_RATE -> {
                val diskLoads = metrics.diskMetrics().diskLoads().associateBy { it.name }
                metrics.diskMetrics().disks().mapNotNull {
                    diskLoads[it.name]?.let { load ->
                        createDiskReadRateMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.DISK_WRITE_RATE -> {
                val diskLoads = metrics.diskMetrics().diskLoads().associateBy { it.name }
                metrics.diskMetrics().disks().mapNotNull {
                    diskLoads[it.name]?.let { load ->
                        createDiskWriteRateMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.MEMORY_USED -> {
                val load = metrics.memoryMetrics().memoryLoad()
                listOf(
                    createMemoryUsedMonitorableItem(load)
                )
            }

            Monitor.Type.NETWORK_UP -> {
                val nicLoads = metrics.networkMetrics().networkInterfaceLoads().associateBy { it.name }
                metrics.networkMetrics().networkInterfaces().mapNotNull {
                    nicLoads[it.name]?.let { load ->
                        createNetworkUpMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.NETWORK_UPLOAD_RATE -> {
                val nicLoads = metrics.networkMetrics().networkInterfaceLoads().associateBy { it.name }
                metrics.networkMetrics().networkInterfaces().mapNotNull {
                    nicLoads[it.name]?.let { load ->
                        createNetworkUploadRateMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.NETWORK_DOWNLOAD_RATE -> {
                val nicLoads = metrics.networkMetrics().networkInterfaceLoads().associateBy { it.name }
                metrics.networkMetrics().networkInterfaces().mapNotNull {
                    nicLoads[it.name]?.let { load ->
                        createNetworkDownloadRateMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.CONTAINER_RUNNING -> {
                containerService.containers().map {
                    createContainerRunningMonitorableItem(it)
                }
            }

            Monitor.Type.CONTAINER_MEMORY_SPACE -> {
                val stats = containerService.containerStats().associateBy { it.id }
                containerService.containers().mapNotNull { container ->
                    stats[container.id]?.let { statistics ->
                        createContainerMemorySpaceMonitorableItem(statistics, container)
                    }
                }
            }

            Monitor.Type.CONTAINER_CPU_LOAD -> {
                val stats = containerService.containerStats().associateBy { it.id }
                containerService.containers().mapNotNull { container ->
                    stats[container.id]?.let { statistics ->
                        createContainerCpuLoadMonitorableItem(statistics, container)
                    }
                }
            }

            Monitor.Type.PROXMOX_GUEST_RUNNING,
            Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
            Monitor.Type.PROXMOX_GUEST_MEMORY_USED -> proxmoxService.guests().filterNot { it.template }.map {
                createProxmoxGuestMonitorableItem(it, type)
            }

            Monitor.Type.UNRAID_VM_RUNNING -> unraidVmService.vms().map { createUnraidVmMonitorableItem(it) }

            Monitor.Type.CONTAINER_HEALTHY -> containerService.containers()
                .filter { it.health != null }
                .map { createContainerHealthyMonitorableItem(it) }

            Monitor.Type.SYSTEMD_SERVICE_FAILED -> systemdServices().orEmpty().map { createSystemdServiceFailedMonitorableItem(it) }

            Monitor.Type.WINDOWS_SERVICE_RUNNING -> windowsServices().orEmpty().map { createWindowsServiceRunningMonitorableItem(it) }

            Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> {
                if (containerUpdateChecker.enabled) {
                    containerService.containers().map {
                        createContainerUpdateAvailableMonitorableItem(it)
                    }
                } else {
                    emptyList()
                }
            }

            Monitor.Type.PROCESS_MEMORY_SPACE -> {
                val memorySize = metrics.memoryMetrics().memoryInfo().totalBytes
                metrics.processesMetrics()
                    .processesInfo(ProcessSort.MEMORY, -1)
                    .processes
                    .map {
                        createProcessMemorySpaceMonitorableItem(it, memorySize)
                    }
            }

            Monitor.Type.PROCESS_CPU_LOAD -> {
                metrics.processesMetrics()
                    .processesInfo(ProcessSort.CPU, -1)
                    .processes
                    .map {
                        createProcessCpuLoadMonitorableItem(it)
                    }
            }

            Monitor.Type.PROCESS_EXISTS -> {
                metrics.processesMetrics()
                    .processesInfo(ProcessSort.PID, -1)
                    .processes
                    .map {
                        createProcessExistsMonitorableItem(it)
                    }
            }

            Monitor.Type.CONNECTIVITY -> {
                val connectivity = metrics.networkMetrics().connectivity()
                listOf(
                    createConnectivityMonitorableItem(connectivity)
                )
            }

            Monitor.Type.EXTERNAL_IP_CHANGED -> {
                val connectivity = metrics.networkMetrics().connectivity()
                listOf(
                    createExternalIpChangeMonitorableItem(connectivity)
                )
            }

            Monitor.Type.SECURITY_UPDATES_AVAILABLE -> listOfNotNull(
                installedSoftwareService.listedUpdates()?.let { createSecurityUpdatesAvailableMonitorableItem(it) }
            )

            Monitor.Type.UPDATES_AVAILABLE -> listOfNotNull(
                installedSoftwareService.listedUpdates()?.let { createUpdatesAvailableMonitorableItem(it) }
            )

            Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> listOfNotNull(
                operatingSystemUpdateService.checkedUpdate()?.let { createOperatingSystemUpdateAvailableMonitorableItem(it) }
            )

            Monitor.Type.WEBSERVER_UP -> {
                checkService.getAll().map {
                    createCheckUpMonitorableItem(it)
                }
            }

            Monitor.Type.CHECK_LATENCY -> {
                checkService.getAll().map {
                    createCheckLatencyMonitorableItem(it)
                }
            }

            Monitor.Type.CHECK_CERTIFICATE_EXPIRY -> {
                checkService.getAll().filter { it.isHttps() }.map {
                    createCheckCertificateExpiryMonitorableItem(it)
                }
            }

            Monitor.Type.DISK_TEMPERATURE -> {
                val diskLoads =
                    metrics.diskMetrics().diskLoads().filter { it.temperature != null }.associateBy { it.name }
                metrics.diskMetrics().disks().mapNotNull {
                    diskLoads[it.name]?.let { load ->
                        createDiskTemperatureMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.DISK_SMART_HEALTH -> {
                val diskLoads = metrics.diskMetrics().diskLoads().associateBy { it.name }
                metrics.diskMetrics().disks().mapNotNull {
                    diskLoads[it.name]?.let { load ->
                        createDiskSmartHealthMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.UPS_OPERATING_NORMALLY -> upsService.upsDevices().map {
                createMonitorIsOperatingNormallyItem(it)
            }

            Monitor.Type.UPS_LOAD_PERCENTAGE -> upsService.upsDevices().map {
                createUpsLoadPercentageMonitoredItem(it)
            }

            Monitor.Type.UPS_LOAD_WATT -> upsService.upsDevices().map {
                createUpsLoadWattMonitoredItem(it)
            }

            Monitor.Type.STORAGE_POOL_HEALTH -> storagePoolService.pools().map {
                createStoragePoolHealthMonitorableItem(it)
            }

            Monitor.Type.GPU_VRAM_USAGE -> {
                val gpuLoads = metrics.gpuMetrics().gpuLoads().associateBy { it.id }
                metrics.gpuMetrics().gpus().mapNotNull {
                    gpuLoads[it.id]?.let { load ->
                        createGpuVramUsageMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.GPU_TEMPERATURE -> {
                val gpuLoads = metrics.gpuMetrics().gpuLoads().associateBy { it.id }
                metrics.gpuMetrics().gpus().mapNotNull {
                    gpuLoads[it.id]?.let { load ->
                        createGpuTemperatureMonitorableItem(it, load)
                    }
                }
            }

            Monitor.Type.GPU_UTILIZATION -> {
                val gpuLoads = metrics.gpuMetrics().gpuLoads().associateBy { it.id }
                metrics.gpuMetrics().gpus().mapNotNull {
                    gpuLoads[it.id]?.let { load ->
                        createGpuUtilizationMonitorableItem(it, load)
                    }
                }
            }
        }
    }

    private fun createMonitorIsOperatingNormallyItem(device: UpsDevice): MonitorableItem = MonitorableItem(
        id = device.id,
        name = "${device.manufacturer} ${device.model}",
        description = "${device.name} is operating normally",
        maxValue = true.toConditionalValue(),
        currentValue = device.metrics.isOperatingNormally()
            .toConditionalValue(),
        type = Monitor.Type.UPS_OPERATING_NORMALLY
    )

    private fun createUpsLoadPercentageMonitoredItem(device: UpsDevice): MonitorableItem = MonitorableItem(
        id = device.id,
        name = "${device.manufacturer} ${device.model}",
        description = null,
        maxValue = MonitoredValue.NumericalValue(100),
        currentValue = device.metrics.loadPercent?.toNumericalValue() ?: MonitoredValue.NumericalValue(-1),
        type = Monitor.Type.UPS_LOAD_PERCENTAGE
    )

    private fun createUpsLoadWattMonitoredItem(device: UpsDevice): MonitorableItem = MonitorableItem(
        id = device.id,
        name = "${device.manufacturer} ${device.model}",
        description = null,
        maxValue = device.realPowerNominalWatts?.toLong()?.toNumericalValue() ?: MonitoredValue.NumericalValue(0),
        currentValue = device.metrics.realPowerLoadWatts?.toNumericalValue() ?: MonitoredValue.NumericalValue(-1),
        type = Monitor.Type.UPS_LOAD_WATT
    )

    private fun createDiskTemperatureMonitorableItem(
        it: Disk,
        load: DiskLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = "${it.sizeBytes} ${it.model}",
        maxValue = MonitoredValue.NumericalValue(120),
        currentValue = load.temperature?.toNumericalValue() ?: MonitoredValue.NumericalValue(-1),
        type = Monitor.Type.DISK_TEMPERATURE
    )

    private fun createGpuVramUsageMonitorableItem(
        gpu: Gpu,
        load: GpuLoad
    ) = MonitorableItem(
        id = gpu.id,
        name = gpu.name,
        description = gpu.vendor,
        maxValue = load.vramTotalBytes.toNumericalValue(),
        currentValue = load.vramUsedBytes.toNumericalValue(),
        type = Monitor.Type.GPU_VRAM_USAGE
    )

    private fun createGpuTemperatureMonitorableItem(
        gpu: Gpu,
        load: GpuLoad
    ) = MonitorableItem(
        id = gpu.id,
        name = gpu.name,
        description = gpu.vendor,
        maxValue = MonitoredValue.NumericalValue(120),
        currentValue = load.health.temperature.toNumericalValue(),
        type = Monitor.Type.GPU_TEMPERATURE
    )

    private fun createGpuUtilizationMonitorableItem(
        gpu: Gpu,
        load: GpuLoad
    ) = MonitorableItem(
        id = gpu.id,
        name = gpu.name,
        description = gpu.vendor,
        maxValue = (100f).toFractionalValue(),
        currentValue = load.coreLoad.toFractionalValue(),
        type = Monitor.Type.GPU_UTILIZATION
    )

    private fun createDiskSmartHealthMonitorableItem(
        it: Disk,
        load: DiskLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = "${it.sizeBytes} ${it.model}",
        maxValue = HealthStatus.CRITICAL.toEnumValue(),
        currentValue = load.health?.status?.toEnumValue() ?: HealthStatus.HEALTHY.toEnumValue(),
        type = Monitor.Type.DISK_SMART_HEALTH
    )

    private fun createStoragePoolHealthMonitorableItem(pool: StoragePool) = MonitorableItem(
        id = pool.id,
        name = pool.name,
        description = pool.statusMessage,
        maxValue = StoragePoolState.UNAVAIL.toEnumValue(),
        currentValue = pool.state.toEnumValue(),
        type = Monitor.Type.STORAGE_POOL_HEALTH
    )

    private fun createUnavailableStoragePoolHealthMonitorableItem(poolId: String) = MonitorableItem(
        id = poolId,
        name = poolId,
        description = null,
        maxValue = StoragePoolState.UNAVAIL.toEnumValue(),
        currentValue = StoragePoolState.UNAVAIL.toEnumValue(),
        type = Monitor.Type.STORAGE_POOL_HEALTH
    )

    private fun createCheckUpMonitorableItem(it: Check) = MonitorableItem(
        id = it.id.toString(),
        name = it.name,
        description = when (it.type) {
            CheckType.HTTP -> "Answers an HTTP request as expected"
            CheckType.TCP -> "Accepts a connection on its port"
            CheckType.PING -> "Answers a reachability probe"
            CheckType.DNS -> "Resolves as expected"
        },
        maxValue = true.toConditionalValue(),
        currentValue = (checkService.latestResult(it.id)?.successful == true).toConditionalValue(),
        type = Monitor.Type.WEBSERVER_UP
    )

    private fun createCheckLatencyMonitorableItem(it: Check) = MonitorableItem(
        id = it.id.toString(),
        name = it.name,
        description = "Answers within its timeout",
        maxValue = (it.timeoutSeconds * 1000L).toNumericalValue(),
        currentValue = (checkService.latestResult(it.id)?.latencyMs ?: 0L).toNumericalValue(),
        type = Monitor.Type.CHECK_LATENCY
    )

    private fun createCheckCertificateExpiryMonitorableItem(it: Check) = MonitorableItem(
        id = it.id.toString(),
        name = it.name,
        description = "Serves a certificate that is not about to expire",
        maxValue = CheckCertificateExpiryMonitor.LONGEST_TRUSTED_LIFETIME_DAYS.toNumericalValue(),
        currentValue = (checkService.latestResultWithCertificate(it.id)?.certificate()
            ?.daysUntilExpiry(Instant.now()) ?: 0).toNumericalValue(),
        type = Monitor.Type.CHECK_CERTIFICATE_EXPIRY
    )

    private fun Check.isHttps() = this is HttpCheck && url.startsWith("https://", ignoreCase = true)

    private fun createExternalIpChangeMonitorableItem(connectivity: Connectivity) = MonitorableItem(
        id = null,
        name = connectivity.externalIp.orEmpty(),
        description = null,
        maxValue = false.toConditionalValue(),
        currentValue = false.toConditionalValue(),
        type = Monitor.Type.EXTERNAL_IP_CHANGED
    )

    private fun createSecurityUpdatesAvailableMonitorableItem(updates: PendingUpdates.Listed) = MonitorableItem(
        id = null,
        name = "Security updates",
        description = "${updates.securityCount} of ${updates.updates.size} available updates are security updates",
        maxValue = true.toConditionalValue(),
        currentValue = (updates.securityCount == 0).toConditionalValue(),
        type = Monitor.Type.SECURITY_UPDATES_AVAILABLE
    )

    private fun createUpdatesAvailableMonitorableItem(updates: PendingUpdates.Listed) = MonitorableItem(
        id = null,
        name = "Updates",
        description = "${updates.updates.size} available updates",
        maxValue = true.toConditionalValue(),
        currentValue = updates.updates.isEmpty().toConditionalValue(),
        type = Monitor.Type.UPDATES_AVAILABLE
    )

    private fun createOperatingSystemUpdateAvailableMonitorableItem(update: OperatingSystemUpdate) = MonitorableItem(
        id = null,
        name = "Operating system update",
        description = "${update.installedVersion} installed, ${update.latestVersion} is the latest",
        maxValue = true.toConditionalValue(),
        currentValue = (!update.isUpdateAvailable).toConditionalValue(),
        type = Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE
    )

    private fun createConnectivityMonitorableItem(connectivity: Connectivity) = MonitorableItem(
        id = null,
        name = connectivity.externalIp.orEmpty(),
        description = null,
        maxValue = true.toConditionalValue(),
        currentValue = (connectivity.connected == true).toConditionalValue(),
        type = Monitor.Type.CONNECTIVITY
    )

    private fun createProcessExistsMonitorableItem(it: Process) = MonitorableItem(
        id = it.processID.toString(),
        name = it.name,
        description = it.path,
        maxValue = true.toConditionalValue(),
        currentValue = true.toConditionalValue(),
        type = Monitor.Type.PROCESS_EXISTS
    )

    private fun createProcessCpuLoadMonitorableItem(it: Process) = MonitorableItem(
        id = it.processID.toString(),
        name = it.name,
        description = it.path,
        maxValue = (100f).toFractionalValue(),
        currentValue = it.cpuPercent.toFractionalValue(),
        type = Monitor.Type.PROCESS_CPU_LOAD
    )

    private fun createProcessMemorySpaceMonitorableItem(
        it: Process,
        memorySize: Long
    ) = MonitorableItem(
        id = it.processID.toString(),
        name = it.name,
        description = it.path,
        maxValue = memorySize.toNumericalValue(),
        currentValue = it.residentSetSize.toNumericalValue(),
        type = Monitor.Type.PROCESS_MEMORY_SPACE
    )

    private fun createContainerCpuLoadMonitorableItem(
        statistics: ContainerMetrics,
        container: Container
    ) = MonitorableItem(
        id = statistics.id,
        name = container.names.joinToString(),
        description = container.image,
        maxValue = (100f).toFractionalValue(),
        currentValue = statistics.cpuUsage.usagePercentTotal.toFractionalValue(),
        type = Monitor.Type.CONTAINER_CPU_LOAD
    )

    private fun createContainerMemorySpaceMonitorableItem(
        statistics: ContainerMetrics,
        container: Container
    ) = MonitorableItem(
        id = statistics.id,
        name = container.names.joinToString(),
        description = container.image,
        maxValue = statistics.memoryUsage.limitBytes.toNumericalValue(),
        currentValue = statistics.memoryUsage.usageBytes.toNumericalValue(),
        type = Monitor.Type.CONTAINER_MEMORY_SPACE
    )

    private fun createContainerUpdateAvailableMonitorableItem(container: Container) = MonitorableItem(
        id = container.id,
        name = container.names.joinToString(),
        description = container.image,
        maxValue = true.toConditionalValue(),
        currentValue = (containerUpdateChecker.updateForContainer(container.id)?.status != ImageUpdateStatus.OUTDATED)
            .toConditionalValue(),
        type = Monitor.Type.CONTAINER_UPDATE_AVAILABLE
    )

    private fun createProxmoxGuestMonitorableItem(guest: ProxmoxGuest, type: Monitor.Type): MonitorableItem {
        val (maxValue, currentValue) = when (type) {
            Monitor.Type.PROXMOX_GUEST_RUNNING ->
                true.toConditionalValue() to (guest.status == ProxmoxGuestStatus.RUNNING).toConditionalValue()

            Monitor.Type.PROXMOX_GUEST_CPU_LOAD ->
                (100f).toFractionalValue() to (guest.metrics?.cpuUsage?.usagePercentTotal ?: 0.0).toFractionalValue()

            Monitor.Type.PROXMOX_GUEST_MEMORY_USED ->
                guest.memoryTotalBytes.toNumericalValue() to (guest.metrics?.memoryUsage?.usageBytes ?: 0L).toNumericalValue()

            else -> throw IllegalArgumentException("$type is not a Proxmox guest monitor")
        }
        return MonitorableItem(
            id = guest.id,
            name = guest.name,
            description = "${guest.kind.name} ${guest.vmid} on ${guest.node}",
            maxValue = maxValue,
            currentValue = currentValue,
            type = type
        )
    }

    private fun createUnraidVmMonitorableItem(vm: UnraidVm) = MonitorableItem(
        id = vm.id,
        name = vm.name,
        description = "Unraid VM",
        maxValue = true.toConditionalValue(),
        currentValue = vm.isRunning().toConditionalValue(),
        type = Monitor.Type.UNRAID_VM_RUNNING
    )

    private fun createContainerHealthyMonitorableItem(container: Container) = MonitorableItem(
        id = container.id,
        name = container.names.joinToString(),
        description = container.image,
        maxValue = true.toConditionalValue(),
        currentValue = container.isHealthy().toConditionalValue(),
        type = Monitor.Type.CONTAINER_HEALTHY
    )

    private fun createSystemdServiceFailedMonitorableItem(service: SystemCtl.ListServicesOutput.Item) = MonitorableItem(
        id = service.unit,
        name = service.unit,
        description = service.description,
        maxValue = true.toConditionalValue(),
        currentValue = service.hasNotFailed().toConditionalValue(),
        type = Monitor.Type.SYSTEMD_SERVICE_FAILED
    )

    private fun createWindowsServiceRunningMonitorableItem(service: WindowsService) = MonitorableItem(
        id = service.name,
        name = service.displayName,
        description = service.name,
        maxValue = true.toConditionalValue(),
        currentValue = (service.state == WindowsService.State.RUNNING).toConditionalValue(),
        type = Monitor.Type.WINDOWS_SERVICE_RUNNING
    )

    private fun createContainerRunningMonitorableItem(it: Container) = MonitorableItem(
        id = it.id,
        name = it.names.joinToString(),
        description = null,
        maxValue = true.toConditionalValue(),
        currentValue = (it.state == State.RUNNING).toConditionalValue(),
        type = Monitor.Type.CONTAINER_RUNNING
    )

    private fun createNetworkDownloadRateMonitorableItem(
        it: NetworkInterface,
        load: NetworkInterfaceLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = it.ipv4.firstOrNull() ?: it.ipv6.firstOrNull() ?: it.mac,
        maxValue = load.values.speed.toNumericalValue(),
        currentValue = load.speed.receiveBytesPerSecond.toNumericalValue(),
        type = Monitor.Type.NETWORK_DOWNLOAD_RATE
    )

    private fun createNetworkUploadRateMonitorableItem(
        it: NetworkInterface,
        load: NetworkInterfaceLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = it.ipv4.firstOrNull() ?: it.ipv6.firstOrNull() ?: it.mac,
        maxValue = load.values.speed.toNumericalValue(),
        currentValue = load.speed.sendBytesPerSecond.toNumericalValue(),
        type = Monitor.Type.NETWORK_UPLOAD_RATE
    )

    private fun createNetworkUpMonitorableItem(
        it: NetworkInterface,
        load: NetworkInterfaceLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = it.ipv4.firstOrNull() ?: it.ipv6.firstOrNull() ?: it.mac,
        maxValue = true.toConditionalValue(),
        currentValue = load.isUp.toConditionalValue(),
        type = Monitor.Type.NETWORK_UP
    )

    private fun createMemoryUsedMonitorableItem(load: MemoryLoad) = MonitorableItem(
        id = null,
        name = "Memory space used",
        description = null,
        maxValue = load.totalBytes.toNumericalValue(),
        currentValue = load.usedBytes.toNumericalValue(),
        type = Monitor.Type.MEMORY_USED
    )

    private fun createDiskWriteRateMonitorableItem(
        it: Disk,
        load: DiskLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = "${it.sizeBytes} ${it.model}",
        maxValue = THEORETICAL_DRIVE_READ_SPEED_LIMIT_BYTES_PER_SECOND.toNumericalValue(),
        currentValue = load.speed.writeBytesPerSecond.toNumericalValue(),
        type = Monitor.Type.DISK_WRITE_RATE
    )

    private fun createDiskReadRateMonitorableItem(
        it: Disk,
        load: DiskLoad
    ) = MonitorableItem(
        id = it.name,
        name = it.name,
        description = "${it.sizeBytes} ${it.model}",
        maxValue = THEORETICAL_DRIVE_READ_SPEED_LIMIT_BYTES_PER_SECOND.toNumericalValue(),
        currentValue = load.speed.readBytesPerSecond.toNumericalValue(),
        type = Monitor.Type.DISK_READ_RATE
    )

    private fun createFileSystemSpaceMonitorableItem(
        it: FileSystem,
        load: FileSystemLoad
    ) = MonitorableItem(
        id = it.id,
        name = it.mount,
        description = it.description,
        maxValue = load.totalSpaceBytes.toNumericalValue(),
        currentValue = load.usableSpaceBytes.toNumericalValue(),
        type = Monitor.Type.FILE_SYSTEM_SPACE
    )

    private fun createMonitorableCpuTempItem(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        MonitoredValue.NumericalValue(120),
        cpuMetrics.cpuHealth.temperatures.average().toNumericalValue(),
        Monitor.Type.CPU_TEMP
    )

    private fun createMonitorableLoadAverageFifteenMinItem(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        cpuInfo.centralProcessor.logicalProcessorCount.toFloat().toFractionalValue(),
        cpuMetrics.loadAverages.fifteenMinutes.toFractionalValue(),
        Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES
    )

    private fun createMonitorableLoadAverageFiveMinItem(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        cpuInfo.centralProcessor.logicalProcessorCount.toFloat().toFractionalValue(),
        cpuMetrics.loadAverages.fiveMinutes.toFractionalValue(),
        Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES
    )

    private fun createCpuLoadMonitorableItem(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        100F.toFractionalValue(),
        cpuMetrics.usagePercentage.toFractionalValue(),
        Monitor.Type.CPU_LOAD
    )

    private fun createCpuIoWaitMonitorableItem(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        100F.toFractionalValue(),
        cpuMetrics.ioWaitPercentage.toFractionalValue(),
        Monitor.Type.CPU_IOWAIT
    )

    private fun monitorableItemLoadAverage(
        cpuInfo: CpuInfo,
        cpuMetrics: CpuLoad,
    ) = MonitorableItem(
        null,
        cpuInfo.centralProcessor.name ?: cpuInfo.centralProcessor.model ?: "",
        null,
        cpuInfo.centralProcessor.logicalProcessorCount.toFloat().toFractionalValue(),
        cpuMetrics.loadAverages.oneMinute.toFractionalValue(),
        Monitor.Type.LOAD_AVERAGE_ONE_MINUTE
    )
}