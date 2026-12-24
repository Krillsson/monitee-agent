package com.krillsson.sysapi.core.monitoring

import java.util.*

abstract class Monitor<out T : MonitoredValue> {
    abstract val id: UUID
    abstract val type: Type
    abstract val config: MonitorConfig<out T>

    enum class Type(val valueType: ValueType) {
        CPU_LOAD(ValueType.Fractional),
        LOAD_AVERAGE_ONE_MINUTE(ValueType.Fractional),
        LOAD_AVERAGE_FIVE_MINUTES(ValueType.Fractional),
        LOAD_AVERAGE_FIFTEEN_MINUTES(ValueType.Fractional),
        CPU_TEMP(ValueType.Numerical),
        FILE_SYSTEM_SPACE(ValueType.Numerical),
        DISK_READ_RATE(ValueType.Numerical),
        DISK_TEMPERATURE(ValueType.Numerical),
        DISK_WRITE_RATE(ValueType.Numerical),
        MEMORY_USED(ValueType.Numerical),
        NETWORK_UP(ValueType.Conditional),
        NETWORK_UPLOAD_RATE(ValueType.Numerical),
        NETWORK_DOWNLOAD_RATE(ValueType.Numerical),
        CONTAINER_RUNNING(ValueType.Conditional),
        CONTAINER_MEMORY_SPACE(ValueType.Numerical),
        CONTAINER_CPU_LOAD(ValueType.Fractional),
        CONTAINER_UPDATE_AVAILABLE(ValueType.Conditional),
        PROCESS_MEMORY_SPACE(ValueType.Numerical),
        PROCESS_CPU_LOAD(ValueType.Fractional),
        PROCESS_EXISTS(ValueType.Conditional),
        CONNECTIVITY(ValueType.Conditional),
        WEBSERVER_UP(ValueType.Conditional),
        CHECK_LATENCY(ValueType.Numerical),
        CHECK_CERTIFICATE_EXPIRY(ValueType.Numerical),
        EXTERNAL_IP_CHANGED(ValueType.Conditional),
        DISK_SMART_HEALTH(ValueType.Enum),
        STORAGE_POOL_HEALTH(ValueType.Enum),
        UPS_OPERATING_NORMALLY(ValueType.Conditional),
        UPS_LOAD_PERCENTAGE(ValueType.Numerical),
        UPS_LOAD_WATT(ValueType.Numerical),
        GPU_VRAM_USAGE(ValueType.Numerical),
        GPU_TEMPERATURE(ValueType.Numerical),
        GPU_UTILIZATION(ValueType.Fractional),
        PROXMOX_GUEST_RUNNING(ValueType.Conditional),
        PROXMOX_GUEST_CPU_LOAD(ValueType.Fractional),
        PROXMOX_GUEST_MEMORY_USED(ValueType.Numerical),
        UNRAID_VM_RUNNING(ValueType.Conditional),
        SECURITY_UPDATES_AVAILABLE(ValueType.Conditional),
        UPDATES_AVAILABLE(ValueType.Conditional),
        OPERATING_SYSTEM_UPDATE_AVAILABLE(ValueType.Conditional),
        SYSTEMD_SERVICE_FAILED(ValueType.Conditional),
        WINDOWS_SERVICE_RUNNING(ValueType.Conditional),
        CONTAINER_HEALTHY(ValueType.Conditional),
        CPU_IOWAIT(ValueType.Fractional)
    }

    enum class ValueType {
        Numerical,
        Fractional,
        Conditional,
        Enum
    }

    enum class Level {
        NORMAL,
        WARNING,
        CRITICAL
    }

    abstract fun selectValue(event: MonitorInput): T?
    abstract fun maxValue(input: MonitorMaxValueInput): T?
    abstract fun isPastThreshold(value: @UnsafeVariance T, threshold: @UnsafeVariance T): Boolean

    open fun canEvaluate(input: MonitorInput): Boolean = true

    fun levelFor(value: @UnsafeVariance T): Level {
        val warningThreshold = config.warningThreshold
        return when {
            isPastThreshold(value, config.threshold) -> Level.CRITICAL
            warningThreshold != null && isPastThreshold(value, warningThreshold) -> Level.WARNING
            else -> Level.NORMAL
        }
    }

    fun supportsWarningThreshold() = type.valueType == ValueType.Numerical || type.valueType == ValueType.Fractional
}