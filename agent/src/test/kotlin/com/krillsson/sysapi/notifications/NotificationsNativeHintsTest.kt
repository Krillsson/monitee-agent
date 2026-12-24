package com.krillsson.sysapi.notifications

import com.krillsson.sysapi.graphql.domain.ContainerImageUpdateAppliedLogEntry
import com.krillsson.sysapi.graphql.domain.OngoingEventLogEntry
import com.krillsson.sysapi.graphql.domain.QuietHoursSummaryLogEntry
import com.krillsson.sysapi.graphql.domain.ResolvedEventLogEntry
import com.krillsson.sysapi.notifications.log.NotificationLogPage
import com.krillsson.sysapi.notifications.ntfy.NtfyApi
import io.kotest.matchers.shouldBe
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.aot.hint.BindingReflectionHintsRegistrar
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates
import org.springframework.core.annotation.AnnotatedElementUtils

class NotificationsNativeHintsTest {

    @ParameterizedTest
    @CsvSource(
        "getTopic",
        "getMessage",
        "getTitle",
        "getClickUrl",
        "getActions"
    )
    fun `registers the ntfy request body for Jackson on native images`(getter: String) {
        // Given
        val hints = boundHints()

        // When
        val registered = RuntimeHintsPredicates.reflection()
            .onMethod(NtfyApi.Notification::class.java.getMethod(getter))
            .test(hints)

        // Then
        registered shouldBe true
    }

    @ParameterizedTest
    @CsvSource(
        "getAction",
        "getLabel",
        "getUrl"
    )
    fun `registers the ntfy action buttons for Jackson on native images`(getter: String) {
        // Given
        val hints = boundHints()

        // When
        val registered = RuntimeHintsPredicates.reflection()
            .onMethod(NtfyApi.Notification.Action::class.java.getMethod(getter))
            .test(hints)

        // Then
        registered shouldBe true
    }

    @ParameterizedTest
    @CsvSource(
        "NotificationLogPage, getEntries",
        "NotificationLogPage, getLatestSequence",
        "NotificationLogPage, getOldestRetainedAt",
        "OngoingEventLogEntry, getSequence",
        "OngoingEventLogEntry, getDelivery",
        "OngoingEventLogEntry, getSuppressionReason",
        "OngoingEventLogEntry, getValue",
        "OngoingEventLogEntry, getMonitoredItemName",
        "ResolvedEventLogEntry, getEndValue",
        "ContainerImageUpdateAppliedLogEntry, getContainerName",
        "QuietHoursSummaryLogEntry, getEventIds"
    )
    fun `registers the notification log for GraphQL on native images`(type: String, getter: String) {
        // Given
        val hints = boundHints()
        val types = listOf(
            NotificationLogPage::class.java,
            OngoingEventLogEntry::class.java,
            ResolvedEventLogEntry::class.java,
            ContainerImageUpdateAppliedLogEntry::class.java,
            QuietHoursSummaryLogEntry::class.java
        ).associateBy { it.simpleName }

        // When
        val registered = RuntimeHintsPredicates.reflection()
            .onMethod(types.getValue(type).getMethod(getter))
            .test(hints)

        // Then
        registered shouldBe true
    }

    private fun boundHints(): RuntimeHints {
        val hints = RuntimeHints()
        val classes = AnnotatedElementUtils.findMergedAnnotation(
            NotificationsNativeHints::class.java,
            RegisterReflectionForBinding::class.java
        )!!.classes.map { it.java }
        BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(), *classes.toTypedArray())
        return hints
    }
}
