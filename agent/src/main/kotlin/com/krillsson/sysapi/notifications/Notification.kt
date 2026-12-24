package com.krillsson.sysapi.notifications

import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.Monitor
import java.time.Duration
import java.time.Instant
import java.util.*

sealed interface Notification {
    data class OngoingEvent(
        val id: UUID,
        val monitorId: UUID,
        val monitoredItemId: String?,
        val monitorType: Monitor.Type,
        val startTime: Instant,
        val threshold: MonitoredValue,
        val warningThreshold: MonitoredValue?,
        val value: MonitoredValue,
        val inertia: Duration,
        val severity: EventSeverity,
        val monitoredItemName: String? = null
    ) : Notification

    data class ResolvedEvent(
        val id: UUID,
        val monitorId: UUID,
        val monitoredItemId: String?,
        val monitorType: Monitor.Type,
        val startTime: Instant,
        val endTime: Instant,
        val threshold: MonitoredValue,
        val startValue: MonitoredValue,
        val endValue: MonitoredValue,
        val severity: EventSeverity,
        val monitoredItemName: String? = null
    ) : Notification

    sealed interface GenericEvent : Notification {
        class UpdateAvailable(
            val id: UUID,
            val timestamp: Instant,
            val currentVersion: String,
            val newVersion: String,
            val downloadUrl: String,
            val publishDate: String,
        ) : GenericEvent

        class MonitoredItemMissing(
            val id: UUID,
            val timestamp: Instant,
            val monitorType: Monitor.Type,
            val monitorId: UUID,
            val monitoredItemId: String?
        ) : GenericEvent

        class ContainerImageUpdateAvailable(
            val id: UUID,
            val timestamp: Instant,
            val containerId: String,
            val containerName: String,
            val imageRef: String,
        ) : GenericEvent

        class ContainerImageUpdateApplied(
            val id: UUID,
            val timestamp: Instant,
            val containerId: String,
            val containerName: String,
            val imageRef: String,
        ) : GenericEvent

        class ContainerImageUpdateDigest(
            val timestamp: Instant,
            val containerNames: List<String>
        ) : GenericEvent

        class QuietHoursSummary(
            val timestamp: Instant,
            val events: List<OngoingEvent>
        ) : GenericEvent

        class Test(
            val timestamp: Instant
        ) : GenericEvent
    }
}

