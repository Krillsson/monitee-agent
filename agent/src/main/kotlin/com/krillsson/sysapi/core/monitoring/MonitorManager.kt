package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.Threads
import com.krillsson.sysapi.core.domain.event.Event
import com.krillsson.sysapi.core.domain.event.PastEvent
import com.krillsson.sysapi.core.monitoring.MonitorConfig
import com.krillsson.sysapi.core.metrics.Metrics
import com.krillsson.sysapi.core.monitoring.event.EventManager
import com.krillsson.sysapi.notifications.Notification
import com.krillsson.sysapi.notifications.NotificationManager
import com.krillsson.sysapi.util.logger
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.*
import java.util.concurrent.TimeUnit

@Component
class MonitorManager(
    private val metrics: Metrics,
    private val eventManager: EventManager,
    private val repository: MonitorRepository,
    private val monitoredItemMissingChecker: MonitoredItemMissingChecker,
    private val clock: Clock,
    private val monitorInputCreator: MonitorInputCreator,
    private val notificationManager: NotificationManager,
    private val monitorFactory: MonitorFactory
) {

    val logger by logger()

    @Scheduled(fixedRate = 15, timeUnit = TimeUnit.SECONDS, scheduler = Threads.SAMPLING_SCHEDULER)
    fun run() {
        val input = monitorInputCreator.createInput(
            activeMonitors.values.map { it.second }
        )

        checkMonitors(
            input
        )
    }

    companion object {
        val logger by logger()
    }

    private lateinit var activeMonitors: MutableMap<UUID, Pair<MonitorMechanism, Monitor<MonitoredValue>>>

    private fun checkMonitors(metricQueryEvent: MonitorInput) {
        activeMonitors.values.toList().forEach { (mechanism, monitor) ->
            val value = monitor.selectValue(metricQueryEvent)
            when {
                value != null -> mechanism.check(
                    monitor,
                    monitor.config,
                    value,
                    monitor.levelFor(value)
                )?.let {
                    eventManager.add(it.event, notifyOrRecord(it, monitor))
                }

                metricQueryEvent.isItemMissing(monitor) -> removeAsItemIsMissing(monitor)
                else -> logger.debug("No reading for monitor {} {}", monitor.type.name, monitor.id)
            }
        }
    }

    @PostConstruct
    fun start() {
        restore()
        eventManager.removeEventsForMonitorsNotIn(activeMonitors.keys)
    }


    @PreDestroy
    fun stop() {
        persist()
    }

    fun getAll() = activeMonitors.map { it.value.second }

    fun getById(id: UUID): Monitor<MonitoredValue>? {
        return activeMonitors[id]?.second
    }

    fun getAllById(monitorIds: Collection<UUID>): List<Monitor<MonitoredValue>> {
        return monitorIds.mapNotNull { id ->
            activeMonitors[id]?.second
        }
    }

    fun getMonitorableItemForType(type: Monitor.Type): List<MonitorableItem> {
        return monitorInputCreator.getMonitorableItemForType(type)
    }

    fun getMonitorableItemForMonitor(id: UUID): MonitorableItem {
        return requireNotNull(getById(id)?.let { monitor -> monitorInputCreator.getMonitorableItemForMonitor(monitor) })
    }

    fun getMonitorableItemsForMonitors(ids: List<UUID>): List<Pair<UUID, MonitorableItem>> {
        return getAllById(ids).mapNotNull { monitor ->
            monitorableItemOrNull(monitor)?.let {
                monitor.id to it
            }
        }
    }

    fun monitorOfTypeByMonitoredItemId(type: Monitor.Type, monitoredItemId: String): List<Monitor<MonitoredValue>> {
        return activeMonitors.values.filter { it.second.type == type && it.second.config.monitoredItemId == monitoredItemId }
            .map { it.second }
    }

    fun add(
        inertia: Duration,
        type: Monitor.Type,
        threshold: MonitoredValue,
        itemId: String?,
        warningThreshold: MonitoredValue? = null
    ): UUID {
        logger.info("Adding monitoring for {} {} with grace period of {}", type.name, itemId.orEmpty(), inertia)
        val config = MonitorConfig(itemId, threshold, inertia, warningThreshold)
        val monitor = monitorFactory.createMonitor(type, UUID.randomUUID(), config)
        validateWarningThreshold(monitor)
        return if (validate(monitor)) {
            register(monitor)
            persist()
            monitor.id
        } else {
            throw IllegalArgumentException("Not mappable to device: $type with $itemId using ${metrics::class.java.simpleName}")
        }
    }

    fun update(
        monitorId: UUID,
        inertia: Duration?,
        threshold: MonitoredValue?,
        warningThreshold: MonitoredValue? = null,
        clearWarningThreshold: Boolean = false
    ): UUID {
        val oldMonitor = getById(monitorId)
        checkNotNull(oldMonitor) { "No monitor with id $monitorId was found" }
        check(inertia != null || threshold != null || warningThreshold != null || clearWarningThreshold) {
            "Either inertia, threshold or a warning threshold change has to be provided"
        }
        require(!(clearWarningThreshold && warningThreshold != null)) {
            "warningThreshold and clearWarningThreshold cannot be combined"
        }
        val updatedConfig = MonitorConfig(
            oldMonitor.config.monitoredItemId,
            threshold ?: oldMonitor.config.threshold,
            inertia ?: oldMonitor.config.inertia,
            if (clearWarningThreshold) null else warningThreshold ?: oldMonitor.config.warningThreshold
        )
        val updatedMonitor = monitorFactory.createMonitor(oldMonitor.type, oldMonitor.id, updatedConfig)
        validateWarningThreshold(updatedMonitor)
        return if (itemStillExists(updatedMonitor)) {
            register(updatedMonitor)
            persist()
            updatedMonitor.id
        } else {
            throw IllegalArgumentException("Not mappable to device: ${oldMonitor.type} with ${oldMonitor.config.monitoredItemId}")
        }
    }

    // Which side of the threshold is the calm one depends on the direction the monitor compares in,
    // so ask the monitor itself: the threshold has to read as past the warning threshold, which
    // holds for both an "above 90%" and a "below 10 GB left" monitor.
    private fun validateWarningThreshold(monitor: Monitor<MonitoredValue>) {
        val warningThreshold = monitor.config.warningThreshold ?: return
        require(monitor.supportsWarningThreshold()) {
            "${monitor.type} does not support a warning threshold"
        }
        require(monitor.isPastThreshold(monitor.config.threshold, warningThreshold)) {
            "Warning threshold $warningThreshold would trigger no earlier than threshold ${monitor.config.threshold}"
        }
    }

    fun remove(id: UUID): Boolean {
        logger.debug("Removing monitor {}", id)
        val removed = activeMonitors.remove(id)
        if (removed != null) {
            logger.info(
                "Removed monitor {} {} ({})",
                removed.second.type.name,
                removed.second.config.monitoredItemId.orEmpty(),
                removed.second.id
            )
        } else {
            logger.warn("No monitor with id {} found", id)
        }
        removed?.let {
            persist()
            eventManager.removeEventsForMonitorId(id)
        }
        return removed != null
    }

    fun replaceMonitoredItemId(oldItemId: String, newItemId: String) {
        val affected = activeMonitors.values
            .map { it.second }
            .filter { it.config.monitoredItemId == oldItemId }
        if (affected.isEmpty()) {
            return
        }
        logger.info("Moving {} monitors from {} to {}", affected.size, oldItemId, newItemId)
        affected.forEach { monitor ->
            val config = MonitorConfig<MonitoredValue>(
                monitoredItemId = newItemId,
                threshold = monitor.config.threshold,
                inertia = monitor.config.inertia,
                warningThreshold = monitor.config.warningThreshold
            )
            val mechanism = activeMonitors.getValue(monitor.id).first
            activeMonitors[monitor.id] = mechanism to monitorFactory.createMonitor(monitor.type, monitor.id, config)
        }
        persist()
    }

    fun removeMonitorOfTypeByMonitoredItemId(type: Monitor.Type, id: String) {
        logger.info("Removing all {} monitors associated with {}", type.name, id)
        monitorOfTypeByMonitoredItemId(type, id).forEach { monitor ->
            remove(monitor.id)
        }
    }

    private fun removeAsItemIsMissing(monitor: Monitor<MonitoredValue>) {
        logger.warn("Removing monitor ${monitor.id} as its item ${monitor.type.name}:${monitor.config.monitoredItemId} is missing")
        monitoredItemMissingChecker.reportItemMissing(monitor)
        remove(monitor.id)
    }

    private fun notifyOrRecord(outcome: MonitorMechanism.Outcome, monitor: Monitor<MonitoredValue>): Boolean {
        val notification = outcome.event.asNotification(monitor.config, monitorableItemOrNull(monitor)?.name)
        return when {
            outcome.notify -> notificationManager.notify(notification)
            else -> {
                notificationManager.recordWithoutNotifying(notification)
                false
            }
        }
    }

    private fun monitorableItemOrNull(monitor: Monitor<MonitoredValue>): MonitorableItem? = try {
        monitorInputCreator.getMonitorableItemForMonitor(monitor)
    } catch (exception: Exception) {
        logger.debug("Could not read the item of monitor {}", monitor.id, exception)
        null
    }

    private fun persist() {
        val monitors = activeMonitors.map { it.value.second }.toList()
        repository.write(monitors)
    }

    private fun restore() {
        activeMonitors = mutableMapOf()
        repository.read().forEach { monitor ->
            register(monitor)
        }
    }

    private fun register(monitor: Monitor<MonitoredValue>) {
        val mechanism = MonitorMechanism(clock)
        activeMonitors[monitor.id] = mechanism to monitor
    }

    private fun validate(monitor: Monitor<MonitoredValue>): Boolean {
        val input = monitorInputCreator.createInput(listOf(monitor))
        return monitor.selectValue(
            input
        ) != null
    }

    private fun itemStillExists(monitor: Monitor<MonitoredValue>): Boolean =
        !monitorInputCreator.createInput(listOf(monitor)).isItemMissing(monitor)

    private fun Event.asNotification(config: MonitorConfig<out MonitoredValue>, monitoredItemName: String?): Notification {
        return when (this) {
            is PastEvent -> Notification.ResolvedEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                monitorType = monitorType,
                startTime = startTime,
                endTime = endTime,
                threshold = threshold,
                startValue = startValue,
                endValue = value,
                severity = severity,
                monitoredItemName = monitoredItemName
            )

            else -> Notification.OngoingEvent(
                id = id,
                monitorId = monitorId,
                monitoredItemId = monitoredItemId,
                monitorType = monitorType,
                startTime = startTime,
                threshold = threshold,
                warningThreshold = config.warningThreshold,
                inertia = config.inertia,
                value = value,
                severity = severity,
                monitoredItemName = monitoredItemName
            )
        }
    }
}

