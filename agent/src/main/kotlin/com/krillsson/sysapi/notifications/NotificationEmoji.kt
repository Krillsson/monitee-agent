package com.krillsson.sysapi.notifications

import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor

object NotificationEmoji {

    private data class Emoji(val character: String, val ntfyTag: String)

    fun decorate(notification: NotificationParameters): NotificationParameters {
        val messageEmoji = notification.monitorType?.emoji()
        return notification.copy(
            title = "${notification.eventType.emoji(notification.severity).character} ${notification.title}",
            message = if (messageEmoji == null) {
                notification.message
            } else {
                "${messageEmoji.character} ${notification.message}"
            }
        )
    }

    fun ntfyTags(notification: NotificationParameters): List<String> {
        return listOfNotNull(
            notification.eventType.emoji(notification.severity).ntfyTag,
            notification.monitorType?.emoji()?.ntfyTag
        )
    }

    private fun NotificationEventType.emoji(severity: EventSeverity?) = when (this) {
        NotificationEventType.ONGOING_EVENT ->
            if (severity == EventSeverity.WARNING) Emoji("⚠️", "warning") else Emoji("🚨", "rotating_light")
        NotificationEventType.RESOLVED_EVENT -> Emoji("✅", "white_check_mark")
        NotificationEventType.UPDATE_AVAILABLE -> Emoji("🆕", "new")
        NotificationEventType.MONITORED_ITEM_MISSING -> Emoji("❓", "question")
        NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE -> Emoji("🐳", "whale")
        NotificationEventType.CONTAINER_IMAGE_UPDATE_APPLIED -> Emoji("🐳", "whale")
        NotificationEventType.CONTAINER_IMAGE_UPDATE_DIGEST -> Emoji("🐳", "whale")
        NotificationEventType.QUIET_HOURS_SUMMARY -> Emoji("🌙", "crescent_moon")
        NotificationEventType.TEST -> Emoji("🔔", "bell")
    }

    private fun Monitor.Type.emoji() = when (this) {
        Monitor.Type.CPU_LOAD,
        Monitor.Type.CONTAINER_CPU_LOAD,
        Monitor.Type.PROXMOX_GUEST_CPU_LOAD,
        Monitor.Type.PROCESS_CPU_LOAD -> Emoji("🖥️", "computer")

        Monitor.Type.LOAD_AVERAGE_ONE_MINUTE,
        Monitor.Type.LOAD_AVERAGE_FIVE_MINUTES,
        Monitor.Type.LOAD_AVERAGE_FIFTEEN_MINUTES -> Emoji("📈", "chart_with_upwards_trend")

        Monitor.Type.CPU_TEMP,
        Monitor.Type.DISK_TEMPERATURE,
        Monitor.Type.GPU_TEMPERATURE -> Emoji("🌡️", "thermometer")

        Monitor.Type.FILE_SYSTEM_SPACE -> Emoji("💾", "floppy_disk")

        Monitor.Type.DISK_READ_RATE,
        Monitor.Type.DISK_WRITE_RATE -> Emoji("💽", "minidisc")

        Monitor.Type.DISK_SMART_HEALTH -> Emoji("🩺", "stethoscope")

        Monitor.Type.STORAGE_POOL_HEALTH -> Emoji("🗄️", "file_cabinet")

        Monitor.Type.MEMORY_USED,
        Monitor.Type.CONTAINER_MEMORY_SPACE,
        Monitor.Type.PROXMOX_GUEST_MEMORY_USED,
        Monitor.Type.PROCESS_MEMORY_SPACE -> Emoji("🧠", "brain")

        Monitor.Type.GPU_VRAM_USAGE,
        Monitor.Type.GPU_UTILIZATION -> Emoji("🎮", "video_game")

        Monitor.Type.NETWORK_UP,
        Monitor.Type.NETWORK_UPLOAD_RATE,
        Monitor.Type.NETWORK_DOWNLOAD_RATE -> Emoji("🌐", "globe_with_meridians")

        Monitor.Type.CONTAINER_RUNNING,
        Monitor.Type.CONTAINER_HEALTHY,
        Monitor.Type.CONTAINER_UPDATE_AVAILABLE -> Emoji("🐳", "whale")

        Monitor.Type.PROCESS_EXISTS,
        Monitor.Type.SYSTEMD_SERVICE_FAILED,
        Monitor.Type.WINDOWS_SERVICE_RUNNING -> Emoji("⚙️", "gear")

        Monitor.Type.CPU_IOWAIT -> Emoji("⏳", "hourglass_flowing_sand")

        Monitor.Type.CONNECTIVITY -> Emoji("📡", "satellite_antenna")

        Monitor.Type.WEBSERVER_UP -> Emoji("🌍", "earth_africa")

        Monitor.Type.CHECK_LATENCY -> Emoji("🐌", "snail")

        Monitor.Type.CHECK_CERTIFICATE_EXPIRY -> Emoji("🔒", "lock")

        Monitor.Type.EXTERNAL_IP_CHANGED -> Emoji("📍", "round_pushpin")

        Monitor.Type.SECURITY_UPDATES_AVAILABLE -> Emoji("🛡️", "shield")

        Monitor.Type.UPDATES_AVAILABLE,
        Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE -> Emoji("📦", "package")

        Monitor.Type.UPS_OPERATING_NORMALLY,
        Monitor.Type.UPS_LOAD_PERCENTAGE,
        Monitor.Type.UPS_LOAD_WATT -> Emoji("🔋", "battery")

        else -> Emoji("📊", "bar_chart")
    }
}
