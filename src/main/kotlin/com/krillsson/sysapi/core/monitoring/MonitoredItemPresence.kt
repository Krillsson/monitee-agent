package com.krillsson.sysapi.core.monitoring

fun MonitorInput.isItemMissing(monitor: Monitor<*>): Boolean {
    val itemId = monitor.config.monitoredItemId
    return when (monitor.type) {
        Monitor.Type.CONTAINER_RUNNING,
        Monitor.Type.CONTAINER_HEALTHY,
        Monitor.Type.CONTAINER_MEMORY_SPACE,
        Monitor.Type.CONTAINER_CPU_LOAD,
        Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> containers.isReadWithout { it.id.equals(itemId, ignoreCase = true) }

        Monitor.Type.PROXMOX_GUEST_RUNNING,
        Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
        Monitor.Type.PROXMOX_GUEST_MEMORY_USED -> proxmoxGuests.isReadWithout { it.id == itemId }

        Monitor.Type.UNRAID_VM_RUNNING -> unraidVms.isReadWithout { it.id == itemId }

        Monitor.Type.PROCESS_MEMORY_SPACE,
        Monitor.Type.PROCESS_CPU_LOAD -> load.processes.isReadWithout { it.processID == itemId?.toInt() }

        Monitor.Type.SYSTEMD_SERVICE_FAILED -> systemdServices.unlessEmpty().isReadWithout { it.unit == itemId }
        Monitor.Type.WINDOWS_SERVICE_RUNNING -> windowsServices.unlessEmpty().isReadWithout { it.name == itemId }

        Monitor.Type.FILE_SYSTEM_SPACE ->
            load.fileSystemLoads.unlessEmpty().isReadWithout { it.id.equals(itemId, ignoreCase = true) }

        Monitor.Type.DISK_READ_RATE,
        Monitor.Type.DISK_WRITE_RATE,
        Monitor.Type.DISK_TEMPERATURE,
        Monitor.Type.DISK_SMART_HEALTH -> load.diskLoads.unlessEmpty().isReadWithout {
            it.name.equals(itemId, ignoreCase = true) || it.serial.equals(itemId, ignoreCase = true)
        }

        Monitor.Type.NETWORK_UP,
        Monitor.Type.NETWORK_UPLOAD_RATE,
        Monitor.Type.NETWORK_DOWNLOAD_RATE -> load.networkInterfaceLoads.unlessEmpty().isReadWithout {
            it.name.equals(itemId, ignoreCase = true) || it.mac.equals(itemId, ignoreCase = true)
        }

        Monitor.Type.GPU_VRAM_USAGE,
        Monitor.Type.GPU_TEMPERATURE,
        Monitor.Type.GPU_UTILIZATION -> load.gpuLoads.unlessEmpty().isReadWithout { it.id == itemId }

        Monitor.Type.UPS_OPERATING_NORMALLY,
        Monitor.Type.UPS_LOAD_PERCENTAGE,
        Monitor.Type.UPS_LOAD_WATT -> upsDeviceMetrics.unlessEmpty().isReadWithout { it.id == itemId }

        Monitor.Type.CPU_LOAD,
        Monitor.Type.CPU_IOWAIT,
        Monitor.Type.CPU_TEMP,
        Monitor.Type.LOAD_AVERAGE_ONE_MINUTE,
        Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES,
        Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES,
        Monitor.Type.MEMORY_USED,
        Monitor.Type.PROCESS_EXISTS,
        Monitor.Type.CONNECTIVITY,
        Monitor.Type.EXTERNAL_IP_CHANGED,
        Monitor.Type.WEBSERVER_UP,
        Monitor.Type.CHECK_LATENCY,
        Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
        Monitor.Type.STORAGE_POOL_HEALTH,
        Monitor.Type.SECURITY_UPDATES_AVAILABLE,
        Monitor.Type.UPDATES_AVAILABLE,
        Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> false
    }
}

private fun <T> List<T>?.isReadWithout(isItem: (T) -> Boolean): Boolean = this != null && none(isItem)

private fun <T> List<T>?.unlessEmpty(): List<T>? = this?.takeIf { it.isNotEmpty() }
