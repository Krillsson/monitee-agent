package com.krillsson.sysapi.core.monitoring.event

import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.persistence.JsonFile
import org.springframework.stereotype.Component
import java.time.OffsetDateTime
import java.util.*

@Component
class EventStore(objectMapper: ObjectMapper) :
    JsonFile<List<EventStore.StoredEvent>>(fileName, MONITORS_TYPE_REFERENCE, objectMapper) {

    data class StoredEvent(
        val id: UUID,
        val monitorId: UUID,
        val monitoredItemId: String?,
        val startTime: OffsetDateTime,
        val endTime: OffsetDateTime?,
        @JsonFormat(with = [JsonFormat.Feature.READ_UNKNOWN_ENUM_VALUES_AS_NULL])
        val monitorType: Monitor.Type?,
        val threshold: Double,
        val value: Double,
        val startValue: Double?,
        val type: Type,
        val severity: EventSeverity? = null,
        val acknowledgedAt: OffsetDateTime? = null,
        val acknowledgementNote: String? = null,
        val notified: Boolean? = null
    ) {
        enum class Type {
            ONGOING,
            PAST
        }
    }


    companion object {
        @JsonTypeInfo(use = JsonTypeInfo.Id.MINIMAL_CLASS)
        val MONITORS_TYPE_REFERENCE: TypeReference<List<StoredEvent>> =
            object : TypeReference<List<StoredEvent>>() {}

        const val fileName = "events.json"
    }
}