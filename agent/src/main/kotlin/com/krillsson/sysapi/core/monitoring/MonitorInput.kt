package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.domain.docker.ContainerImageUpdate
import com.krillsson.sysapi.core.domain.docker.ContainerMetrics
import com.krillsson.sysapi.core.domain.system.SystemLoad
import com.krillsson.sysapi.core.check.CheckResult
import com.krillsson.sysapi.proxmox.ProxmoxGuest
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdate
import com.krillsson.sysapi.softwareupdates.PendingUpdates
import com.krillsson.sysapi.storagepool.StoragePool
import com.krillsson.sysapi.unraid.UnraidVm
import com.krillsson.sysapi.ups.UpsDevice
import com.krillsson.sysapi.windows.services.WindowsService

class MonitorInput(
    val load: SystemLoad,
    val containers: List<Container>?,
    val containerStats: List<ContainerMetrics>,
    val containerImageUpdates: List<ContainerImageUpdate>,
    val checkResults: List<CheckResult>,
    val upsDeviceMetrics: List<UpsDevice.Metrics>,
    val storagePools: List<StoragePool>,
    val checkCertificateResults: List<CheckResult> = emptyList(),
    val proxmoxGuests: List<ProxmoxGuest>? = null,
    val unraidVms: List<UnraidVm>? = null,
    val softwareUpdates: PendingUpdates.Listed? = null,
    val operatingSystemUpdate: OperatingSystemUpdate? = null,
    val systemdServices: List<SystemCtl.ListServicesOutput.Item>? = null,
    val windowsServices: List<WindowsService>? = null,
)