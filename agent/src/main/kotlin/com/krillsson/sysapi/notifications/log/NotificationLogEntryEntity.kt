package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.history.db.converters.StringListJsonConverter
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.notifications.NotificationEventType
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import java.time.Instant
import java.util.*

@Entity
class NotificationLogEntryEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val sequence: Long? = null,
    val timestamp: Instant,
    @Enumerated(EnumType.STRING)
    val kind: NotificationEventType,
    @Enumerated(EnumType.STRING)
    val delivery: NotificationDelivery,
    @Enumerated(EnumType.STRING)
    val suppressionReason: NotificationSuppressionReason?,
    @Convert(converter = StringListJsonConverter::class)
    val channels: List<String>,
    val title: String,
    val message: String,
    val eventId: UUID? = null,
    val monitorId: UUID? = null,
    @Enumerated(EnumType.STRING)
    val monitorType: Monitor.Type? = null,
    val monitoredItemId: String? = null,
    val monitoredItemName: String? = null,
    @Enumerated(EnumType.STRING)
    val severity: EventSeverity? = null,
    val value: Double? = null,
    val startValue: Double? = null,
    val threshold: Double? = null,
    val startTime: Instant? = null,
    val endTime: Instant? = null,
    val containerId: String? = null,
    val containerName: String? = null,
    val imageRef: String? = null,
    val currentVersion: String? = null,
    val newVersion: String? = null,
    @Convert(converter = StringListJsonConverter::class)
    val containerNames: List<String>? = null,
    @Convert(converter = StringListJsonConverter::class)
    val eventIds: List<String>? = null
)
