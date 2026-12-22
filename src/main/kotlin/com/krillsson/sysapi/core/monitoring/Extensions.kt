package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.smart.HealthStatus
import com.krillsson.sysapi.storagepool.StoragePoolState
import kotlin.enums.EnumEntries
import kotlin.math.roundToInt
import kotlin.math.roundToLong

fun Long.toNumericalValue() = MonitoredValue.NumericalValue(this)
fun Boolean.toConditionalValue() = MonitoredValue.ConditionalValue(this)
fun Float.toFractionalValue() = MonitoredValue.FractionalValue(this)
fun Float.toNumericalValue() = MonitoredValue.NumericalValue(this.toLong())
fun Int.toNumericalValue() = MonitoredValue.NumericalValue(this.toLong())
fun Double.toFractionalValue() = MonitoredValue.FractionalValue(this.toFloat())
fun Double.toConditionalValue() = if (this == 1.0) true.toConditionalValue() else false.toConditionalValue()

fun <E : Enum<E>> Double.toEnumFromDouble(entries: EnumEntries<E>): E = entries[this.roundToInt()]
fun <E : Enum<E>> Double.toEnumValue(entries: EnumEntries<E>): MonitoredValue.EnumValue<E> =
    MonitoredValue.EnumValue(this.toEnumFromDouble(entries))

fun <E : Enum<E>> String.toEnumFromString(entries: EnumEntries<E>): E? =
    entries.firstOrNull { it.name.equals(this, ignoreCase = true) }

fun <E : Enum<E>> String.toEnumValueFromString(entries: EnumEntries<E>): MonitoredValue.EnumValue<E>? =
    this.toEnumFromString(entries)?.let { MonitoredValue.EnumValue(it) }

fun <E : Enum<E>> MonitoredValue.EnumValue<E>.asMonitorType(): Monitor.Type {
    return when (value::class) {
        HealthStatus::class -> Monitor.Type.DISK_SMART_HEALTH
        StoragePoolState::class -> Monitor.Type.STORAGE_POOL_HEALTH
        else -> throw IllegalStateException("Unknown monitor enum type ${value::class}")
    }
}

fun <E : Enum<E>> E.toEnumValue(): MonitoredValue.EnumValue<E> =
    MonitoredValue.EnumValue(this)

fun <E : Enum<E>> Monitor.Type.toEnumEntries(): EnumEntries<E>? =
    when (this) {
        Monitor.Type.DISK_SMART_HEALTH -> HealthStatus.entries as EnumEntries<E>
        Monitor.Type.STORAGE_POOL_HEALTH -> StoragePoolState.entries as EnumEntries<E>
        Monitor.Type.CPU_LOAD,
        Monitor.Type.LOAD_AVERAGE_ONE_MINUTE,
        Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES,
        Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES,
        Monitor.Type.CPU_TEMP,
        Monitor.Type.FILE_SYSTEM_SPACE,
        Monitor.Type.DISK_READ_RATE,
        Monitor.Type.DISK_TEMPERATURE,
        Monitor.Type.DISK_WRITE_RATE,
        Monitor.Type.MEMORY_USED,
        Monitor.Type.NETWORK_UP,
        Monitor.Type.NETWORK_UPLOAD_RATE,
        Monitor.Type.NETWORK_DOWNLOAD_RATE,
        Monitor.Type.CONTAINER_RUNNING,
        Monitor.Type.CONTAINER_MEMORY_SPACE,
        Monitor.Type.CONTAINER_CPU_LOAD,
        Monitor.Type.CONTAINER_UPDATE_AVAILABLE,
        Monitor.Type.PROCESS_MEMORY_SPACE,
        Monitor.Type.PROCESS_CPU_LOAD,
        Monitor.Type.PROCESS_EXISTS,
        Monitor.Type.CONNECTIVITY,
        Monitor.Type.WEBSERVER_UP,
        Monitor.Type.CHECK_LATENCY,
        Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
        Monitor.Type.EXTERNAL_IP_CHANGED,
        Monitor.Type.UPS_OPERATING_NORMALLY,
        Monitor.Type.UPS_LOAD_WATT,
        Monitor.Type.UPS_LOAD_PERCENTAGE,
        Monitor.Type.GPU_VRAM_USAGE,
        Monitor.Type.GPU_TEMPERATURE,
        Monitor.Type.GPU_UTILIZATION,
        Monitor.Type.PROXMOX_GUEST_RUNNING,
        Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
        Monitor.Type.PROXMOX_GUEST_MEMORY_USED,
        Monitor.Type.UNRAID_VM_RUNNING,
        Monitor.Type.SECURITY_UPDATES_AVAILABLE,
        Monitor.Type.UPDATES_AVAILABLE,
        Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE,
        Monitor.Type.SYSTEMD_SERVICE_FAILED,
        Monitor.Type.WINDOWS_SERVICE_RUNNING,
        Monitor.Type.CONTAINER_HEALTHY,
        Monitor.Type.CPU_IOWAIT -> null
    }


fun Double.toNumericalValue() = this.roundToLong().toNumericalValue()
fun MonitoredValue.asDouble(): Double = when (this) {
    is MonitoredValue.ConditionalValue -> if (value) 1.0 else 0.0
    is MonitoredValue.FractionalValue -> value.toDouble()
    is MonitoredValue.NumericalValue -> value.toDouble()
    is MonitoredValue.EnumValue<*> -> value.ordinal.toDouble()
}

fun <E : Enum<E>> Double.toMonitoredValue(type: Monitor.Type): MonitoredValue = when (type.valueType) {
    Monitor.ValueType.Numerical -> toNumericalValue()
    Monitor.ValueType.Fractional -> toFractionalValue()
    Monitor.ValueType.Conditional -> toConditionalValue()
    Monitor.ValueType.Enum -> toEnumValue(requireNotNull(type.toEnumEntries<E>()) { "$type is not mappable to enum entries" })
}
