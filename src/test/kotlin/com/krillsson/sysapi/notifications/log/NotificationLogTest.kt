package com.krillsson.sysapi.notifications.log

import com.krillsson.sysapi.config.NotificationsConfiguration
import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.core.monitoring.MutableClock
import com.krillsson.sysapi.notifications.Notification
import com.krillsson.sysapi.notifications.NotificationEventType
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.UUID

class NotificationLogTest {

    @TempDir
    lateinit var directory: Path

    private val started = Instant.parse("2026-12-01T12:00:00Z")
    private val clock = MutableClock(started)
    private val store = mutableMapOf<String, String>()
    private lateinit var database: NotificationLogDatabase

    @BeforeEach
    fun setUp() {
        database = NotificationLogDatabase(directory)
    }

    @AfterEach
    fun tearDown() {
        database.close()
    }

    private fun log(config: NotificationsConfiguration.LogConfiguration = NotificationsConfiguration.LogConfiguration()) =
        notificationLog(database.repository, clock, config, store)

    private fun digest() = Notification.GenericEvent.ContainerImageUpdateDigest(clock.instant(), listOf("nginx"))

    private fun ongoingEvent() = Notification.OngoingEvent(
        id = UUID.fromString("00000000-0000-0000-0000-000000000001"),
        monitorId = UUID.fromString("00000000-0000-0000-0000-000000000002"),
        monitoredItemId = "sda",
        monitorType = Monitor.Type.CPU_LOAD,
        startTime = Instant.parse("2026-12-01T11:55:00Z"),
        threshold = MonitoredValue.FractionalValue(0.9f),
        warningThreshold = null,
        value = MonitoredValue.FractionalValue(0.95f),
        inertia = Duration.ZERO,
        severity = EventSeverity.CRITICAL,
        monitoredItemName = "Samsung SSD"
    )

    private fun NotificationLog.recordEach(
        count: Int,
        notification: () -> Notification = ::digest,
        outcome: NotificationOutcome = NotificationOutcome.sentTo(listOf("ntfy"))
    ) {
        repeat(count) {
            clock.advance(Duration.ofMinutes(1))
            database.transaction { record(notification(), outcome, "title", "message") }
        }
    }

    private fun NotificationLogPage.sequences() = entries.map { it.sequence }

    @Test
    fun `numbers entries in increasing sequence and keeps counting after they are purged`() {
        // Given
        val log = log(NotificationsConfiguration.LogConfiguration(maxEntries = 0))
        log.recordEach(3)
        database.transaction { log.purge() }

        // When
        log.recordEach(1)

        // Then
        log.page(NotificationLogQuery()).sequences() shouldBe listOf(4L)
        log.page(NotificationLogQuery()).latestSequence shouldBe 4
    }

    @Test
    fun `reports a latest sequence of 0 before anything is logged`() {
        // When
        val page = log().page(NotificationLogQuery())

        // Then
        page.entries.shouldBeEmpty()
        page.latestSequence shouldBe 0
    }

    @Test
    fun `returns the entries after a cursor oldest first`() {
        // Given
        val log = log()
        log.recordEach(5)

        // When
        val page = log.page(NotificationLogQuery(after = 2, limit = 2))

        // Then
        page.sequences() shouldBe listOf(3L, 4L)
        page.latestSequence shouldBe 5
    }

    @Test
    fun `returns the newest entries first without a cursor and pages back with before`() {
        // Given
        val log = log()
        log.recordEach(5)

        // When
        val newest = log.page(NotificationLogQuery(limit = 2))
        val older = log.page(NotificationLogQuery(before = 4, limit = 2))

        // Then
        newest.sequences() shouldBe listOf(5L, 4L)
        older.sequences() shouldBe listOf(3L, 2L)
    }

    @Test
    fun `narrows the page to the requested kinds and leaves an empty list unfiltered`() {
        // Given
        val log = log()
        log.recordEach(1)
        log.recordEach(1, ::ongoingEvent)
        log.recordEach(1)

        // When
        val ongoing = log.page(NotificationLogQuery(kinds = listOf(NotificationEventType.ONGOING_EVENT)))
        val all = log.page(NotificationLogQuery(kinds = emptyList()))

        // Then
        ongoing.sequences() shouldBe listOf(2L)
        all.sequences() shouldBe listOf(3L, 2L, 1L)
    }

    @Test
    fun `leaves out entries written before since`() {
        // Given
        val log = log()
        log.recordEach(3)

        // When
        val page = log.page(NotificationLogQuery(since = started.plus(Duration.ofMinutes(2))))

        // Then
        page.sequences() shouldBe listOf(3L, 2L)
    }

    @Test
    fun `keeps the fields of an ongoing event`() {
        // Given
        val log = log()
        log.recordEach(1, ::ongoingEvent, NotificationOutcome.sentTo(listOf("ntfy", "Gotify")))

        // When
        val entry = log.page(NotificationLogQuery()).entries.single()

        // Then
        entry.kind shouldBe NotificationEventType.ONGOING_EVENT
        entry.delivery shouldBe NotificationDelivery.SENT
        entry.channels shouldBe listOf("ntfy", "Gotify")
        entry.eventId shouldBe UUID.fromString("00000000-0000-0000-0000-000000000001")
        entry.monitorId shouldBe UUID.fromString("00000000-0000-0000-0000-000000000002")
        entry.monitorType shouldBe Monitor.Type.CPU_LOAD
        entry.monitoredItemId shouldBe "sda"
        entry.monitoredItemName shouldBe "Samsung SSD"
        entry.severity shouldBe EventSeverity.CRITICAL
        entry.value shouldBe 0.95f.toDouble()
        entry.threshold shouldBe 0.9f.toDouble()
        entry.startTime shouldBe Instant.parse("2026-12-01T11:55:00Z")
        entry.timestamp shouldBe started.plus(Duration.ofMinutes(1))
    }

    @Test
    fun `keeps the reason a notification was suppressed`() {
        // Given
        val log = log()
        log.recordEach(1, outcome = NotificationOutcome.snoozed)

        // When
        val entry = log.page(NotificationLogQuery()).entries.single()

        // Then
        entry.delivery shouldBe NotificationDelivery.SUPPRESSED
        entry.suppressionReason shouldBe NotificationSuppressionReason.SNOOZED
        entry.channels.shouldBeEmpty()
    }

    @Test
    fun `leaves test notifications out`() {
        // Given
        val log = log()

        // When
        log.recordEach(1, { Notification.GenericEvent.Test(clock.instant()) })

        // Then
        log.page(NotificationLogQuery()).entries.shouldBeEmpty()
    }

    @Test
    fun `purges entries older than the retention`() {
        // Given
        val log = log(NotificationsConfiguration.LogConfiguration(olderThan = 30))
        log.recordEach(1)
        clock.advance(Duration.ofDays(30))
        log.recordEach(1)

        // When
        database.transaction { log.purge() }

        // Then
        val page = log.page(NotificationLogQuery())
        page.sequences() shouldBe listOf(2L)
        page.oldestRetainedAt shouldBe clock.instant().minus(Duration.ofDays(30))
    }

    @Test
    fun `purges the oldest entries over the cap and reports the log complete after them`() {
        // Given
        val log = log(NotificationsConfiguration.LogConfiguration(maxEntries = 2))
        log.recordEach(4)

        // When
        database.transaction { log.purge() }

        // Then
        val page = log.page(NotificationLogQuery())
        page.sequences() shouldBe listOf(4L, 3L)
        page.oldestRetainedAt shouldBe started.plus(Duration.ofMinutes(2))
    }

    @Test
    fun `reports the log complete since it was first started while nothing was purged`() {
        // Given
        val log = log()
        log.recordEach(2)

        // When
        database.transaction { log.purge() }
        val restarted = log()

        // Then
        restarted.page(NotificationLogQuery()).oldestRetainedAt shouldBe started
    }
}
