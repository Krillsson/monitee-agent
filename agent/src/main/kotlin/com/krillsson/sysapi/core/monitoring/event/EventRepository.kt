package com.krillsson.sysapi.core.monitoring.event

import com.krillsson.sysapi.core.domain.event.Event
import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.domain.event.OngoingEvent
import com.krillsson.sysapi.core.domain.event.PastEvent
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.toConditionalValue
import com.krillsson.sysapi.core.monitoring.toEnumEntries
import com.krillsson.sysapi.core.monitoring.toEnumValue
import com.krillsson.sysapi.core.monitoring.toFractionalValue
import com.krillsson.sysapi.core.monitoring.toNumericalValue
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.util.toOffsetDateTime
import org.springframework.stereotype.Component

@Component
class EventRepository(private val store: EventStore) {

    fun read(): List<Event> {
        return store.read().orEmpty().mapNotNull { stored -> stored.monitorType?.let { stored.asEvent(it) } }
    }

    fun write(value: List<Event>) {
        store.write(value.map { it.asStoredEvent() })
    }

    private fun EventStore.StoredEvent.asEvent(monitorType: Monitor.Type): Event {
        return when (type) {
            EventStore.StoredEvent.Type.ONGOING -> OngoingEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                monitorType = monitorType,
                startTime = startTime.toInstant(),
                threshold = mapValueToMonitorValue(monitorType) { it.threshold },
                value = mapValueToMonitorValue(monitorType) { it.value },
                severity = severity ?: EventSeverity.CRITICAL,
                acknowledgedAt = acknowledgedAt?.toInstant(),
                acknowledgementNote = acknowledgementNote,
                notified = notified ?: true
            )

            EventStore.StoredEvent.Type.PAST -> PastEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                startTime = startTime.toInstant(),
                endTime = requireNotNull(endTime) { "endTime is required for past events" }.toInstant(),
                type = monitorType,
                threshold = mapValueToMonitorValue(monitorType) { it.threshold },
                endValue = mapValueToMonitorValue(monitorType) { it.value },
                startValue = mapValueToMonitorValue(monitorType) { it.startValue ?: 0.0 },
                severity = severity ?: EventSeverity.CRITICAL,
                acknowledgedAt = acknowledgedAt?.toInstant(),
                acknowledgementNote = acknowledgementNote
            )
        }
    }

    private fun <E : Enum<E>> EventStore.StoredEvent.mapValueToMonitorValue(
        monitorType: Monitor.Type,
        mapper: (EventStore.StoredEvent) -> Double
    ): MonitoredValue {
        return when (monitorType.valueType) {
            Monitor.ValueType.Numerical -> mapper(this).toNumericalValue()
            Monitor.ValueType.Fractional -> mapper(this).toFractionalValue()
            Monitor.ValueType.Conditional -> mapper(this).toConditionalValue()
            Monitor.ValueType.Enum -> mapper(this).toEnumValue(
                requireNotNull(monitorType.toEnumEntries<E>()) { "$monitorType is not mappable to enum entries" }
            )
        }
    }

    private fun Event.asStoredEvent(): EventStore.StoredEvent {
        return when (this) {
            is PastEvent -> EventStore.StoredEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                startTime = startTime.toOffsetDateTime(),
                endTime = endTime.toOffsetDateTime(),
                monitorType = monitorType,
                threshold = threshold.asDouble(),
                value = value.asDouble(),
                startValue = startValue.asDouble(),
                type = EventStore.StoredEvent.Type.PAST,
                severity = severity,
                acknowledgedAt = acknowledgedAt?.toOffsetDateTime(),
                acknowledgementNote = acknowledgementNote
            )

            is OngoingEvent -> EventStore.StoredEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                startTime = startTime.toOffsetDateTime(),
                endTime = null,
                monitorType = monitorType,
                threshold = threshold.asDouble(),
                value = value.asDouble(),
                startValue = null,
                type = EventStore.StoredEvent.Type.ONGOING,
                severity = severity,
                acknowledgedAt = acknowledgedAt?.toOffsetDateTime(),
                acknowledgementNote = acknowledgementNote,
                notified = notified
            )

            else -> throw IllegalArgumentException("Unknown event type encountered $this")
        }
    }

    private fun MonitoredValue.asDouble(): Double {
        return when (this) {
            is MonitoredValue.ConditionalValue -> if (value) 1.0 else 0.0
            is MonitoredValue.FractionalValue -> value.toDouble()
            is MonitoredValue.NumericalValue -> value.toDouble()
            is MonitoredValue.EnumValue<*> -> value.ordinal.toDouble()
        }
    }
}