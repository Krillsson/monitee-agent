package com.krillsson.sysapi.notifications

import com.krillsson.sysapi.config.NotificationsConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.monitoring.event.EventManager
import com.krillsson.sysapi.mqtt.MqttNotificationService
import com.krillsson.sysapi.notifications.NotificationPolicyStore.StoredNotificationPolicy
import com.krillsson.sysapi.notifications.log.NotificationLogEntryEntity
import com.krillsson.sysapi.notifications.log.notificationLog
import com.krillsson.sysapi.notifications.log.recordingNotificationLogRepository
import com.krillsson.sysapi.notifications.ntfy.NtfyService
import com.krillsson.sysapi.notifications.webhook.WebhookService
import com.krillsson.sysapi.persistence.KeyValueRepository
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.util.UUID

fun inMemoryKeyValueRepository(store: MutableMap<String, String>): KeyValueRepository {
    val repository = mockk<KeyValueRepository>()
    every { repository.get(any()) } answers { store[firstArg()] }
    every { repository.put(any(), anyNullable()) } answers {
        val key = firstArg<String>()
        val value = secondArg<String?>()
        if (value != null) store[key] = value else store.remove(key)
    }
    every { repository.remove(any()) } answers { store.remove(firstArg<String>()) != null }
    return repository
}

fun inMemoryNotificationPolicyStore(
    holder: MutableList<StoredNotificationPolicy> = mutableListOf()
): NotificationPolicyStore {
    val store = mockk<NotificationPolicyStore>()
    every { store.read() } answers { holder.lastOrNull() }
    every { store.write(any()) } answers { holder.add(firstArg()) }
    return store
}

fun notificationManagerRecordingTo(
    rows: MutableList<NotificationLogEntryEntity>,
    clock: Clock = Clock.systemUTC()
): NotificationManager {
    val configFile = mockk<YAMLConfigFile> {
        every { notifications } returns NotificationsConfiguration(serverName = "test-server")
    }
    val eventManager = mockk<EventManager> {
        every { ongoingEventById(any()) } returns null
    }
    return NotificationManager(
        serverIdService = mockk { every { serverId } returns UUID.fromString("11111111-2222-3333-4444-555555555555") },
        ntfyService = mockk<NtfyService>(relaxed = true) {
            every { enabled } returns true
            every { channels } returns listOf("ntfy")
        },
        webhookService = mockk<WebhookService>(relaxed = true) { every { enabled } returns false },
        mqttNotificationService = mockk<MqttNotificationService>(relaxed = true) { every { enabled } returns false },
        notificationFormatter = mockk { every { formatNotification(any(), any()) } returns ("title" to "message") },
        configFile = configFile,
        deeplinkCreator = mockk(relaxed = true),
        snoozeNotificationsService = SnoozeNotificationsService(inMemoryKeyValueRepository(mutableMapOf()), clock),
        notificationPolicyService = NotificationPolicyService(inMemoryNotificationPolicyStore(), clock),
        eventManager = eventManager,
        notificationLog = notificationLog(recordingNotificationLogRepository(rows), clock),
        clock = clock
    )
}
