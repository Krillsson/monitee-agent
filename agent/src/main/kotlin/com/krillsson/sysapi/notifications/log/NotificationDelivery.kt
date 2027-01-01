package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.notifications.SuppressionReason

enum class NotificationDelivery {
    SENT,
    NO_CHANNEL,
    SUPPRESSED,
    RECORDED_ONLY
}

enum class NotificationSuppressionReason {
    SNOOZED,
    ACKNOWLEDGED,
    COOLDOWN,
    QUIET_HOURS,
    RECOVERY
}

data class NotificationOutcome(
    val delivery: NotificationDelivery,
    val suppressionReason: NotificationSuppressionReason? = null,
    val channels: List<String> = emptyList()
) {
    companion object {
        val recordedOnly = NotificationOutcome(NotificationDelivery.RECORDED_ONLY)
        val snoozed = NotificationOutcome(NotificationDelivery.SUPPRESSED, NotificationSuppressionReason.SNOOZED)

        fun suppressed(reason: SuppressionReason) = NotificationOutcome(
            NotificationDelivery.SUPPRESSED,
            NotificationSuppressionReason.valueOf(reason.name)
        )

        fun sentTo(channels: List<String>) = NotificationOutcome(
            delivery = if (channels.isEmpty()) NotificationDelivery.NO_CHANNEL else NotificationDelivery.SENT,
            channels = channels
        )
    }
}
