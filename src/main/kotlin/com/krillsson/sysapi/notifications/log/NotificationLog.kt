package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.Threads
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.asDouble
import com.krillsson.sysapi.notifications.Notification
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.persistence.KeyValueRepository
import com.krillsson.sysapi.util.logger
import jakarta.annotation.PostConstruct
import org.springframework.data.domain.PageRequest
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class NotificationLog(
    private val repository: NotificationLogRepository,
    private val keyValueRepository: KeyValueRepository,
    yamlConfigFile: YAMLConfigFile,
    private val clock: Clock
) {
    companion object {
        const val DEFAULT_LIMIT = 100
        const val MAX_LIMIT = 1000
        private const val COMPLETE_SINCE_KEY = "notificationLogCompleteSince"
        val loggedKinds = NotificationEventType.entries - NotificationEventType.TEST
    }

    private val logger by logger()

    private val config = yamlConfigFile.notifications.log

    @PostConstruct
    fun start() {
        if (keyValueRepository.get(COMPLETE_SINCE_KEY) == null) {
            keyValueRepository.put(COMPLETE_SINCE_KEY, clock.instant().toString())
        }
    }

    fun record(notification: Notification, outcome: NotificationOutcome, title: String, message: String) {
        val entity = notification.asEntity(outcome, title, message)
        if (entity != null) {
            repository.save(entity)
        }
    }

    fun page(query: NotificationLogQuery): NotificationLogPage {
        val kinds = query.kinds.takeUnless { it.isNullOrEmpty() } ?: loggedKinds
        val limit = PageRequest.of(0, query.limit.coerceIn(1, MAX_LIMIT))
        val after = query.after ?: 0
        val before = query.before ?: Long.MAX_VALUE
        val since = query.since ?: Instant.EPOCH
        val entries = when {
            query.after != null -> repository.findOldestFirst(after, before, since, kinds, limit)
            else -> repository.findNewestFirst(after, before, since, kinds, limit)
        }
        return NotificationLogPage(
            entries = entries,
            latestSequence = repository.latestSequence() ?: 0,
            oldestRetainedAt = maxOf(completeSince(), retentionCutoff(clock.instant()))
        )
    }

    @Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS, scheduler = Threads.IO_SCHEDULER)
    @Transactional
    fun purge() {
        val cutoff = retentionCutoff(clock.instant())
        val expired = repository.deleteOlderThan(cutoff)
        val firstOverCap = repository.findNewest(PageRequest.of(config.maxEntries.coerceAtLeast(0), 1)).firstOrNull()
        val overCap = when (firstOverCap) {
            null -> 0
            else -> repository.deleteUpTo(requireNotNull(firstOverCap.sequence))
        }
        val completeSince = listOfNotNull(completeSince(), cutoff, firstOverCap?.timestamp).max()
        keyValueRepository.put(COMPLETE_SINCE_KEY, completeSince.toString())
        if (expired > 0 || overCap > 0) {
            logger.info("Purged {} expired and {} surplus notification log entries", expired, overCap)
        }
    }

    private fun retentionCutoff(now: Instant): Instant = now.minus(config.olderThan, config.unit)

    private fun completeSince(): Instant = keyValueRepository.get(COMPLETE_SINCE_KEY)?.let { Instant.parse(it) }
        ?: clock.instant()

    private fun Notification.asEntity(
        outcome: NotificationOutcome,
        title: String,
        message: String
    ): NotificationLogEntryEntity? {
        val timestamp = clock.instant()
        val entry = { kind: NotificationEventType -> EntryBuilder(timestamp, kind, outcome, title, message) }
        return when (this) {
            is Notification.OngoingEvent -> entry(NotificationEventType.ONGOING_EVENT).build(
                eventId = id,
                monitorId = monitorId,
                monitorType = monitorType,
                monitoredItemId = monitoredItemId,
                monitoredItemName = monitoredItemName,
                severity = severity,
                value = value.asDouble(),
                threshold = threshold.asDouble(),
                startTime = startTime
            )

            is Notification.ResolvedEvent -> entry(NotificationEventType.RESOLVED_EVENT).build(
                eventId = id,
                monitorId = monitorId,
                monitorType = monitorType,
                monitoredItemId = monitoredItemId,
                monitoredItemName = monitoredItemName,
                severity = severity,
                value = endValue.asDouble(),
                startValue = startValue.asDouble(),
                threshold = threshold.asDouble(),
                startTime = startTime,
                endTime = endTime
            )

            is Notification.GenericEvent.UpdateAvailable -> entry(NotificationEventType.UPDATE_AVAILABLE).build(
                eventId = id,
                currentVersion = currentVersion,
                newVersion = newVersion
            )

            is Notification.GenericEvent.MonitoredItemMissing -> entry(NotificationEventType.MONITORED_ITEM_MISSING).build(
                eventId = id,
                monitorId = monitorId,
                monitorType = monitorType,
                monitoredItemId = monitoredItemId
            )

            is Notification.GenericEvent.ContainerImageUpdateAvailable -> entry(NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE).build(
                eventId = id,
                containerId = containerId,
                containerName = containerName,
                imageRef = imageRef
            )

            is Notification.GenericEvent.ContainerImageUpdateApplied -> entry(NotificationEventType.CONTAINER_IMAGE_UPDATE_APPLIED).build(
                eventId = id,
                containerId = containerId,
                containerName = containerName,
                imageRef = imageRef
            )

            is Notification.GenericEvent.ContainerImageUpdateDigest -> entry(NotificationEventType.CONTAINER_IMAGE_UPDATE_DIGEST).build(
                containerNames = containerNames
            )

            is Notification.GenericEvent.QuietHoursSummary -> entry(NotificationEventType.QUIET_HOURS_SUMMARY).build(
                eventIds = events.map { it.id.toString() }
            )

            is Notification.GenericEvent.Test -> null
        }
    }

    private class EntryBuilder(
        val timestamp: Instant,
        val kind: NotificationEventType,
        val outcome: NotificationOutcome,
        val title: String,
        val message: String
    ) {
        fun build(
            eventId: UUID? = null,
            monitorId: UUID? = null,
            monitorType: Monitor.Type? = null,
            monitoredItemId: String? = null,
            monitoredItemName: String? = null,
            severity: EventSeverity? = null,
            value: Double? = null,
            startValue: Double? = null,
            threshold: Double? = null,
            startTime: Instant? = null,
            endTime: Instant? = null,
            containerId: String? = null,
            containerName: String? = null,
            imageRef: String? = null,
            currentVersion: String? = null,
            newVersion: String? = null,
            containerNames: List<String>? = null,
            eventIds: List<String>? = null
        ) = NotificationLogEntryEntity(
            timestamp = timestamp,
            kind = kind,
            delivery = outcome.delivery,
            suppressionReason = outcome.suppressionReason,
            channels = outcome.channels,
            title = title,
            message = message,
            eventId = eventId,
            monitorId = monitorId,
            monitorType = monitorType,
            monitoredItemId = monitoredItemId,
            monitoredItemName = monitoredItemName,
            severity = severity,
            value = value,
            startValue = startValue,
            threshold = threshold,
            startTime = startTime,
            endTime = endTime,
            containerId = containerId,
            containerName = containerName,
            imageRef = imageRef,
            currentVersion = currentVersion,
            newVersion = newVersion,
            containerNames = containerNames,
            eventIds = eventIds
        )
    }
}

data class NotificationLogQuery(
    val after: Long? = null,
    val before: Long? = null,
    val since: Instant? = null,
    val kinds: List<NotificationEventType>? = null,
    val limit: Int = NotificationLog.DEFAULT_LIMIT
)

data class NotificationLogPage(
    val entries: List<NotificationLogEntryEntity>,
    val latestSequence: Long,
    val oldestRetainedAt: Instant
)
