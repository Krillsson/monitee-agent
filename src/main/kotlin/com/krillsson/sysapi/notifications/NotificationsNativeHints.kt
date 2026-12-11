package com.krillsson.sysapi.notifications

import com.krillsson.sysapi.graphql.domain.ContainerImageUpdateAppliedLogEntry
import com.krillsson.sysapi.graphql.domain.ContainerImageUpdateAvailableLogEntry
import com.krillsson.sysapi.graphql.domain.ContainerImageUpdateDigestLogEntry
import com.krillsson.sysapi.graphql.domain.MonitoredItemMissingLogEntry
import com.krillsson.sysapi.graphql.domain.NotificationLogEntry
import com.krillsson.sysapi.graphql.domain.OngoingEventLogEntry
import com.krillsson.sysapi.graphql.domain.QuietHoursSummaryLogEntry
import com.krillsson.sysapi.graphql.domain.ResolvedEventLogEntry
import com.krillsson.sysapi.graphql.domain.UpdateAvailableLogEntry
import com.krillsson.sysapi.graphql.mutations.NotificationPolicyInput
import com.krillsson.sysapi.graphql.mutations.QuietHoursInput
import com.krillsson.sysapi.notifications.log.NotificationDelivery
import com.krillsson.sysapi.notifications.log.NotificationLogPage
import com.krillsson.sysapi.notifications.log.NotificationSuppressionReason
import com.krillsson.sysapi.notifications.ntfy.NtfyApi
import com.krillsson.sysapi.notifications.webhook.WebhookPayload
import java.time.DayOfWeek
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@RegisterReflectionForBinding(
    WebhookInfo::class,
    WebhookPayload::class,
    NtfyApi.Notification::class,
    NtfyApi.Notification.Action::class,
    MqttInfo::class,
    Notification.GenericEvent.ContainerImageUpdateAvailable::class,
    Notification.GenericEvent.ContainerImageUpdateDigest::class,
    NotificationPolicy::class,
    NotificationPolicyStore.StoredNotificationPolicy::class,
    NotificationPolicyStore.StoredNotificationPolicy.StoredQuietHours::class,
    QuietHours::class,
    DayOfWeek::class,
    SuppressedNotificationCounts::class,
    TestNotificationResult::class,
    NotificationPolicyInput::class,
    QuietHoursInput::class,
    NotificationLogPage::class,
    NotificationLogEntry::class,
    OngoingEventLogEntry::class,
    ResolvedEventLogEntry::class,
    MonitoredItemMissingLogEntry::class,
    UpdateAvailableLogEntry::class,
    ContainerImageUpdateAvailableLogEntry::class,
    ContainerImageUpdateAppliedLogEntry::class,
    ContainerImageUpdateDigestLogEntry::class,
    QuietHoursSummaryLogEntry::class,
    NotificationEventType::class,
    NotificationDelivery::class,
    NotificationSuppressionReason::class,
)
class NotificationsNativeHints
