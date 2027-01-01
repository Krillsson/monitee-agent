package com.krillsson.sysapi.graphql.domain

import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.toMonitoredValue
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.notifications.log.NotificationDelivery
import com.krillsson.sysapi.notifications.log.NotificationLogEntryEntity
import com.krillsson.sysapi.notifications.log.NotificationSuppressionReason
import java.time.Instant
import java.util.UUID
import com.krillsson.sysapi.core.monitoring.Monitor as CoreMonitor

data class NotificationLogHeader(
    val sequence: Long,
    val timestamp: Instant,
    val kind: NotificationEventType,
    val delivery: NotificationDelivery,
    val suppressionReason: NotificationSuppressionReason?,
    val channels: List<String>,
    val title: String,
    val message: String
)

sealed class NotificationLogEntry(header: NotificationLogHeader) {
    val sequence = header.sequence
    val timestamp = header.timestamp
    val kind = header.kind
    val delivery = header.delivery
    val suppressionReason = header.suppressionReason
    val channels = header.channels
    val title = header.title
    val message = header.message
}

class OngoingEventLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val monitorId: UUID,
    val monitorType: CoreMonitor.Type,
    val monitoredItemId: String?,
    val monitoredItemName: String?,
    val severity: EventSeverity,
    val value: MonitoredValue,
    val threshold: MonitoredValue,
    val startTime: Instant
) : NotificationLogEntry(header)

class ResolvedEventLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val monitorId: UUID,
    val monitorType: CoreMonitor.Type,
    val monitoredItemId: String?,
    val monitoredItemName: String?,
    val severity: EventSeverity,
    val startValue: MonitoredValue,
    val endValue: MonitoredValue,
    val threshold: MonitoredValue,
    val startTime: Instant,
    val endTime: Instant
) : NotificationLogEntry(header)

class MonitoredItemMissingLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val monitorId: UUID,
    val monitorType: CoreMonitor.Type,
    val monitoredItemId: String?
) : NotificationLogEntry(header)

class UpdateAvailableLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val currentVersion: String,
    val newVersion: String
) : NotificationLogEntry(header)

class ContainerImageUpdateAvailableLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val containerId: String,
    val containerName: String,
    val imageRef: String
) : NotificationLogEntry(header)

class ContainerImageUpdateAppliedLogEntry(
    header: NotificationLogHeader,
    val eventId: UUID,
    val containerId: String,
    val containerName: String,
    val imageRef: String
) : NotificationLogEntry(header)

class ContainerImageUpdateDigestLogEntry(
    header: NotificationLogHeader,
    val containerNames: List<String>
) : NotificationLogEntry(header)

class QuietHoursSummaryLogEntry(
    header: NotificationLogHeader,
    val eventIds: List<UUID>
) : NotificationLogEntry(header)

fun NotificationLogEntryEntity.asNotificationLogEntry(): NotificationLogEntry {
    val header = NotificationLogHeader(
        sequence = requireNotNull(sequence),
        timestamp = timestamp,
        kind = kind,
        delivery = delivery,
        suppressionReason = suppressionReason,
        channels = channels,
        title = title,
        message = message
    )
    return when (kind) {
        NotificationEventType.ONGOING_EVENT -> OngoingEventLogEntry(
            header = header,
            eventId = required(eventId),
            monitorId = required(monitorId),
            monitorType = required(monitorType),
            monitoredItemId = monitoredItemId,
            monitoredItemName = monitoredItemName,
            severity = required(severity),
            value = monitoredValue(value),
            threshold = monitoredValue(threshold),
            startTime = required(startTime)
        )

        NotificationEventType.RESOLVED_EVENT -> ResolvedEventLogEntry(
            header = header,
            eventId = required(eventId),
            monitorId = required(monitorId),
            monitorType = required(monitorType),
            monitoredItemId = monitoredItemId,
            monitoredItemName = monitoredItemName,
            severity = required(severity),
            startValue = monitoredValue(startValue),
            endValue = monitoredValue(value),
            threshold = monitoredValue(threshold),
            startTime = required(startTime),
            endTime = required(endTime)
        )

        NotificationEventType.MONITORED_ITEM_MISSING -> MonitoredItemMissingLogEntry(
            header = header,
            eventId = required(eventId),
            monitorId = required(monitorId),
            monitorType = required(monitorType),
            monitoredItemId = monitoredItemId
        )

        NotificationEventType.UPDATE_AVAILABLE -> UpdateAvailableLogEntry(
            header = header,
            eventId = required(eventId),
            currentVersion = required(currentVersion),
            newVersion = required(newVersion)
        )

        NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE -> ContainerImageUpdateAvailableLogEntry(
            header = header,
            eventId = required(eventId),
            containerId = required(containerId),
            containerName = required(containerName),
            imageRef = required(imageRef)
        )

        NotificationEventType.CONTAINER_IMAGE_UPDATE_APPLIED -> ContainerImageUpdateAppliedLogEntry(
            header = header,
            eventId = required(eventId),
            containerId = required(containerId),
            containerName = required(containerName),
            imageRef = required(imageRef)
        )

        NotificationEventType.CONTAINER_IMAGE_UPDATE_DIGEST -> ContainerImageUpdateDigestLogEntry(
            header = header,
            containerNames = containerNames.orEmpty()
        )

        NotificationEventType.QUIET_HOURS_SUMMARY -> QuietHoursSummaryLogEntry(
            header = header,
            eventIds = eventIds.orEmpty().map { UUID.fromString(it) }
        )

        NotificationEventType.TEST -> throw IllegalStateException("Test notifications are not logged, found entry $sequence")
    }
}

private fun NotificationLogEntryEntity.monitoredValue(value: Double?): MonitoredValue =
    required(value).toMonitoredValue<Nothing>(required(monitorType)).asMonitoredValue()

private fun <T> NotificationLogEntryEntity.required(value: T?): T =
    requireNotNull(value) { "Notification log entry $sequence of kind $kind is missing a field" }
