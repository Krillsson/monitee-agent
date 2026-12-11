package com.krillsson.sysapi.graphql.domain

import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.notifications.log.NotificationDelivery
import com.krillsson.sysapi.notifications.log.NotificationLogEntryEntity
import com.krillsson.sysapi.smart.HealthStatus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class NotificationLogTest {

    private val eventId = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val monitorId = UUID.fromString("00000000-0000-0000-0000-000000000002")
    private val startTime = Instant.parse("2026-12-01T11:55:00Z")

    private fun entity(
        kind: NotificationEventType,
        monitorType: Monitor.Type? = null,
        value: Double? = null,
        startValue: Double? = null,
        threshold: Double? = null,
        eventIds: List<String>? = null
    ) = NotificationLogEntryEntity(
        sequence = 7,
        timestamp = Instant.parse("2026-12-01T12:00:00Z"),
        kind = kind,
        delivery = NotificationDelivery.SENT,
        suppressionReason = null,
        channels = listOf("ntfy"),
        title = "title",
        message = "message",
        eventId = eventId,
        monitorId = monitorId,
        monitorType = monitorType,
        severity = EventSeverity.CRITICAL,
        value = value,
        startValue = startValue,
        threshold = threshold,
        startTime = startTime,
        endTime = Instant.parse("2026-12-01T12:00:00Z"),
        eventIds = eventIds
    )

    @Test
    fun `maps an ongoing event to its own type with the values of its monitor`() {
        // When
        val entry = entity(NotificationEventType.ONGOING_EVENT, Monitor.Type.CPU_LOAD, value = 0.95, threshold = 0.9)
            .asNotificationLogEntry()

        // Then
        val ongoing = entry.shouldBeInstanceOf<OngoingEventLogEntry>()
        ongoing.sequence shouldBe 7
        ongoing.channels shouldBe listOf("ntfy")
        ongoing.eventId shouldBe eventId
        ongoing.value shouldBe FractionalValue(0.95f)
        ongoing.threshold shouldBe FractionalValue(0.9f)
    }

    @Test
    fun `maps the start and end value of a resolved enum monitor`() {
        // When
        val entry = entity(
            NotificationEventType.RESOLVED_EVENT,
            Monitor.Type.DISK_SMART_HEALTH,
            value = HealthStatus.entries.first().ordinal.toDouble(),
            startValue = HealthStatus.entries.last().ordinal.toDouble(),
            threshold = HealthStatus.entries.first().ordinal.toDouble()
        ).asNotificationLogEntry()

        // Then
        val resolved = entry.shouldBeInstanceOf<ResolvedEventLogEntry>()
        resolved.endValue shouldBe EnumValue(HealthStatus.entries.first().name, 0, Monitor.Type.DISK_SMART_HEALTH)
        resolved.startValue.shouldBeInstanceOf<EnumValue>().name shouldBe HealthStatus.entries.last().name
    }

    @Test
    fun `maps the events listed by a quiet hours summary`() {
        // When
        val entry = entity(NotificationEventType.QUIET_HOURS_SUMMARY, eventIds = listOf(eventId.toString()))
            .asNotificationLogEntry()

        // Then
        entry.shouldBeInstanceOf<QuietHoursSummaryLogEntry>().eventIds shouldBe listOf(eventId)
    }
}
