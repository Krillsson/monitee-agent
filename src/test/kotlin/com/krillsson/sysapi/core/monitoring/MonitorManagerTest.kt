package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.core.check.CHECK_ID
import com.krillsson.sysapi.core.check.CheckResult
import com.krillsson.sysapi.core.check.CheckType
import com.krillsson.sysapi.core.connectivity.ConnectivityCheckService
import com.krillsson.sysapi.core.domain.event.OngoingEvent
import com.krillsson.sysapi.core.domain.filesystem.FileSystemLoad
import com.krillsson.sysapi.core.monitoring.event.EventManager
import com.krillsson.sysapi.docker.container
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.notifications.NotificationManager
import com.krillsson.sysapi.notifications.log.NotificationDelivery
import com.krillsson.sysapi.notifications.log.NotificationLogEntryEntity
import com.krillsson.sysapi.notifications.notificationManagerRecordingTo
import com.krillsson.sysapi.core.domain.event.EventSeverity
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class MonitorManagerTest {

    private val inertia = Duration.ofMinutes(5)

    private fun manager(
        repository: MonitorRepository,
        eventManager: EventManager = mockk(relaxed = true),
        monitorInputCreator: MonitorInputCreator = mockk(relaxed = true),
        notificationManager: NotificationManager = mockk(relaxed = true),
        clock: Clock = Clock.systemUTC()
    ) = MonitorManager(
        metrics = mockk(relaxed = true),
        eventManager = eventManager,
        repository = repository,
        monitoredItemMissingChecker = mockk(relaxed = true),
        clock = clock,
        monitorInputCreator = monitorInputCreator,
        notificationManager = notificationManager,
        monitorFactory = MonitorFactory(Clock.systemUTC())
    ).also { it.start() }

    @Test
    fun `purges events left behind by monitors that were not restored from disk`() {
        // Given
        val restoredMonitorId = UUID.randomUUID()
        val restoredMonitor = mockk<Monitor<MonitoredValue>>(relaxed = true)
        every { restoredMonitor.id } returns restoredMonitorId

        val eventManager = mockk<EventManager>(relaxed = true)
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns listOf(restoredMonitor)

        // When
        manager(repository, eventManager)

        // Then
        verify { eventManager.removeEventsForMonitorsNotIn(setOf(restoredMonitorId)) }
    }

    @Test
    fun `stores the warning threshold of a new monitor`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val written = slot<List<Monitor<MonitoredValue>>>()
        every { repository.write(capture(written)) } returns Unit

        // When
        manager(repository).add(inertia, Monitor.Type.CPU_LOAD, 90f.toFractionalValue(), null, 70f.toFractionalValue())

        // Then
        written.captured.single().config.warningThreshold shouldBe 70f.toFractionalValue()
    }

    @Test
    fun `rejects a warning threshold that would not trigger before the threshold`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()

        // When
        val thrown = shouldThrow<IllegalArgumentException> {
            manager(repository).add(
                inertia,
                Monitor.Type.CPU_LOAD,
                90f.toFractionalValue(),
                null,
                95f.toFractionalValue()
            )
        }

        // Then
        thrown.message shouldBe "Warning threshold FractionalValue(value=95.0) would trigger no earlier " +
            "than threshold FractionalValue(value=90.0)"
    }

    @Test
    fun `accepts a warning threshold above the threshold for a monitor that alerts on a falling value`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val written = slot<List<Monitor<MonitoredValue>>>()
        every { repository.write(capture(written)) } returns Unit

        val fileSystem = mockk<FileSystemLoad>()
        every { fileSystem.id } returns "fs-1"
        every { fileSystem.usableSpaceBytes } returns 100L
        val input = mockk<MonitorInput>()
        every { input.load.fileSystemLoads } returns listOf(fileSystem)
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.createInput(any()) } returns input

        // When
        manager(repository, monitorInputCreator = creator).add(
            inertia,
            Monitor.Type.FILE_SYSTEM_SPACE,
            10L.toNumericalValue(),
            "fs-1",
            50L.toNumericalValue()
        )

        // Then
        written.captured.single().config.warningThreshold shouldBe 50L.toNumericalValue()
    }

    private fun inputWithCertificateExpiringIn(days: Long): MonitorInputCreator {
        val result = CheckResult(
            id = UUID.randomUUID(),
            checkId = CHECK_ID,
            checkType = CheckType.HTTP,
            timestamp = Instant.now(),
            successful = true,
            latencyMs = 100,
            message = "OK",
            responseCode = 200,
            errorBody = null,
            resolvedValues = null,
            certificateExpiresAt = Instant.now().plus(Duration.ofDays(days))
        )
        val input = mockk<MonitorInput>()
        every { input.checkCertificateResults } returns listOf(result)
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.createInput(any()) } returns input
        return creator
    }

    @Test
    fun `accepts a certificate expiry warning at 30 days with critical at 7`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val written = slot<List<Monitor<MonitoredValue>>>()
        every { repository.write(capture(written)) } returns Unit

        // When
        manager(repository, monitorInputCreator = inputWithCertificateExpiringIn(60)).add(
            inertia,
            Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
            7L.toNumericalValue(),
            CHECK_ID.toString(),
            30L.toNumericalValue()
        )

        // Then
        val monitor = written.captured.single()
        monitor.type shouldBe Monitor.Type.CHECK_CERTIFICATE_EXPIRY
        monitor.config.threshold shouldBe 7L.toNumericalValue()
        monitor.config.warningThreshold shouldBe 30L.toNumericalValue()
    }

    @Test
    fun `rejects a certificate expiry warning that would not trigger before critical`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()

        // When
        val thrown = shouldThrow<IllegalArgumentException> {
            manager(repository, monitorInputCreator = inputWithCertificateExpiringIn(60)).add(
                inertia,
                Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
                7L.toNumericalValue(),
                CHECK_ID.toString(),
                5L.toNumericalValue()
            )
        }

        // Then
        thrown.message shouldBe "Warning threshold NumericalValue(value=5) would trigger no earlier " +
            "than threshold NumericalValue(value=7)"
    }

    @Test
    fun `clears a certificate expiry warning on update and keeps alerting below critical`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val written = slot<List<Monitor<MonitoredValue>>>()
        every { repository.write(capture(written)) } returns Unit
        val manager = manager(repository, monitorInputCreator = inputWithCertificateExpiringIn(60))
        val id = manager.add(
            inertia,
            Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
            7L.toNumericalValue(),
            CHECK_ID.toString(),
            30L.toNumericalValue()
        )

        // When
        manager.update(id, null, null, null, clearWarningThreshold = true)

        // Then
        val monitor = written.captured.single()
        monitor.config.warningThreshold shouldBe null
        monitor.levelFor(20L.toNumericalValue()) shouldBe Monitor.Level.NORMAL
        monitor.levelFor(6L.toNumericalValue()) shouldBe Monitor.Level.CRITICAL
    }

    @Test
    fun `rejects a warning threshold on a monitor type that has no level between normal and alerting`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()

        // When
        val thrown = shouldThrow<IllegalArgumentException> {
            manager(repository).add(
                inertia,
                Monitor.Type.NETWORK_UP,
                true.toConditionalValue(),
                MONITORED_ITEM_ID,
                true.toConditionalValue()
            )
        }

        // Then
        thrown.message shouldBe "NETWORK_UP does not support a warning threshold"
    }

    @Test
    fun `clears a warning threshold on update`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val written = slot<List<Monitor<MonitoredValue>>>()
        every { repository.write(capture(written)) } returns Unit
        val manager = manager(repository)
        val id = manager.add(inertia, Monitor.Type.CPU_LOAD, 90f.toFractionalValue(), null, 70f.toFractionalValue())

        // When
        manager.update(id, null, null, null, clearWarningThreshold = true)

        // Then
        written.captured.single().config.warningThreshold shouldBe null
    }

    @Test
    fun `refuses to both set and clear a warning threshold in one update`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val manager = manager(repository)
        val id = manager.add(inertia, Monitor.Type.CPU_LOAD, 90f.toFractionalValue(), null)

        // When
        val thrown = shouldThrow<IllegalArgumentException> {
            manager.update(id, null, null, 70f.toFractionalValue(), clearWarningThreshold = true)
        }

        // Then
        thrown.message shouldBe "warningThreshold and clearWarningThreshold cannot be combined"
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `records whether the notification manager sent the raise on the ongoing event`(sent: Boolean) {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val eventManager = mockk<EventManager>(relaxed = true)
        val notificationManager = mockk<NotificationManager>()
        every { notificationManager.notify(any()) } returns sent
        var now = Instant.parse("2026-09-08T12:00:00Z")
        val clock = mockk<Clock>()
        every { clock.instant() } answers { now }
        val manager = manager(
            repository,
            eventManager,
            inputWithCertificateExpiringIn(3),
            notificationManager,
            clock
        )
        manager.add(Duration.ZERO, Monitor.Type.CHECK_CERTIFICATE_EXPIRY, 7L.toNumericalValue(), CHECK_ID.toString())

        // When
        manager.run()
        now = now.plusSeconds(15)
        manager.run()

        // Then
        verify(exactly = 1) { notificationManager.notify(any()) }
        verify { eventManager.add(match { it is OngoingEvent }, sent) }
    }

    @Test
    fun `keeps a proxmox monitor while proxmox is unavailable and drops it once its guest is gone`() {
        // Given
        val monitor = MonitorFactory(Clock.systemUTC()).createMonitor(
            Monitor.Type.PROXMOX_GUEST_RUNNING,
            UUID.randomUUID(),
            MonitorConfig("100", true.toConditionalValue(), inertia)
        )
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns listOf(monitor)
        val missingChecker = mockk<MonitoredItemMissingChecker>(relaxed = true)
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        val unavailable = mockk<MonitorInput>(relaxed = true)
        every { unavailable.proxmoxGuests } returns null
        val withoutGuest = mockk<MonitorInput>(relaxed = true)
        every { withoutGuest.proxmoxGuests } returns emptyList()
        every { creator.createInput(any()) } returnsMany listOf(unavailable, withoutGuest)
        val manager = MonitorManager(
            metrics = mockk(relaxed = true),
            eventManager = mockk(relaxed = true),
            repository = repository,
            monitoredItemMissingChecker = missingChecker,
            clock = Clock.systemUTC(),
            monitorInputCreator = creator,
            notificationManager = mockk(relaxed = true),
            monitorFactory = MonitorFactory(Clock.systemUTC())
        ).also { it.start() }

        // When
        manager.run()
        val keptWhileUnavailable = manager.getById(monitor.id)
        manager.run()

        // Then
        keptWhileUnavailable shouldBe monitor
        manager.getById(monitor.id) shouldBe null
        verify(exactly = 1) { missingChecker.reportItemMissing(monitor) }
    }

    @Test
    fun `keeps a restored connectivity monitor when it runs before the first connectivity check`() {
        // Given
        val monitor = MonitorFactory(Clock.systemUTC()).createMonitor(
            Monitor.Type.CONNECTIVITY,
            UUID.randomUUID(),
            MonitorConfig(null, true.toConditionalValue(), inertia)
        )
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns listOf(monitor)
        val input = mockk<MonitorInput>()
        every { input.load.connectivity } returns ConnectivityCheckService.defaultConnectivity
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.createInput(any()) } returns input
        val manager = manager(repository, monitorInputCreator = creator)

        // When
        manager.run()

        // Then
        manager.getById(monitor.id) shouldBe monitor
    }

    private fun containerCpuMonitor(containerId: String) = MonitorFactory(Clock.systemUTC()).createMonitor(
        Monitor.Type.CONTAINER_CPU_LOAD,
        UUID.randomUUID(),
        MonitorConfig(containerId, 90f.toFractionalValue(), inertia)
    )

    private fun inputWithContainersWithoutStats(vararg ids: String): MonitorInputCreator {
        val input = mockk<MonitorInput>()
        every { input.containers } returns ids.map { container(it, it) }
        every { input.containerStats } returns emptyList()
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.createInput(any()) } returns input
        return creator
    }

    @Test
    fun `drops every monitor whose item is gone in one run and keeps those without a reading`() {
        // Given
        val gone = listOf(containerCpuMonitor("gone-1"), containerCpuMonitor("gone-2"))
        val withoutReading = containerCpuMonitor("web")
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns gone + withoutReading
        val manager = manager(repository, monitorInputCreator = inputWithContainersWithoutStats("web"))

        // When
        manager.run()

        // Then
        manager.getAll() shouldBe listOf(withoutReading)
    }

    @Test
    fun `updates a monitor that has no reading right now`() {
        // Given
        val monitor = containerCpuMonitor("web")
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns listOf(monitor)
        val manager = manager(repository, monitorInputCreator = inputWithContainersWithoutStats("web"))

        // When
        manager.update(monitor.id, null, 50f.toFractionalValue())

        // Then
        manager.getById(monitor.id)?.config?.threshold shouldBe 50f.toFractionalValue()
    }

    @Test
    fun `still hands out the readable items when one of them cannot be read`() {
        // Given
        val unreadable = containerCpuMonitor("unreadable")
        val readable = containerCpuMonitor("web")
        val item = MonitorableItem(
            id = "web",
            name = "web",
            description = null,
            maxValue = 100f.toFractionalValue(),
            currentValue = 5f.toFractionalValue(),
            type = Monitor.Type.CONTAINER_CPU_LOAD
        )
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns listOf(unreadable, readable)
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.getMonitorableItemForMonitor(unreadable) } throws NoSuchElementException()
        every { creator.getMonitorableItemForMonitor(readable) } returns item
        val manager = manager(repository, monitorInputCreator = creator)

        // When
        val items = manager.getMonitorableItemsForMonitors(listOf(unreadable.id, readable.id))

        // Then
        items shouldBe listOf(readable.id to item)
    }

    @Test
    fun `logs a lowered severity without notifying`() {
        // Given
        val repository = mockk<MonitorRepository>(relaxed = true)
        every { repository.read() } returns emptyList()
        val eventManager = mockk<EventManager>(relaxed = true)
        val clock = MutableClock()
        val logged = mutableListOf<NotificationLogEntryEntity>()
        var expiresInDays = 60L
        val input = mockk<MonitorInput>()
        every { input.checkCertificateResults } answers {
            listOf(
                CheckResult(
                    id = UUID.randomUUID(),
                    checkId = CHECK_ID,
                    checkType = CheckType.HTTP,
                    timestamp = clock.instant(),
                    successful = true,
                    latencyMs = 100,
                    message = "OK",
                    responseCode = 200,
                    errorBody = null,
                    resolvedValues = null,
                    certificateExpiresAt = Instant.now().plus(Duration.ofDays(expiresInDays))
                )
            )
        }
        val creator = mockk<MonitorInputCreator>(relaxed = true)
        every { creator.createInput(any()) } returns input
        every { creator.getMonitorableItemForMonitor(any()) } returns MonitorableItem(
            id = CHECK_ID.toString(),
            name = "example.com",
            description = null,
            maxValue = 365L.toNumericalValue(),
            currentValue = 3L.toNumericalValue(),
            type = Monitor.Type.CHECK_CERTIFICATE_EXPIRY
        )
        val manager = manager(repository, eventManager, creator, notificationManagerRecordingTo(logged, clock), clock)
        manager.add(
            Duration.ZERO,
            Monitor.Type.CHECK_CERTIFICATE_EXPIRY,
            7L.toNumericalValue(),
            CHECK_ID.toString(),
            30L.toNumericalValue()
        )
        expiresInDays = 3
        manager.run()
        clock.advance(Duration.ofSeconds(15))
        manager.run()

        // When
        expiresInDays = 20
        manager.run()
        clock.advance(Duration.ofSeconds(15))
        manager.run()

        // Then
        logged.map { Triple(it.kind, it.severity, it.delivery) } shouldBe listOf(
            Triple(NotificationEventType.ONGOING_EVENT, EventSeverity.CRITICAL, NotificationDelivery.SENT),
            Triple(NotificationEventType.ONGOING_EVENT, EventSeverity.WARNING, NotificationDelivery.RECORDED_ONLY)
        )
        logged.map { it.monitoredItemName } shouldBe listOf("example.com", "example.com")
        verify { eventManager.add(match { it is OngoingEvent && it.severity == EventSeverity.WARNING }, false) }
    }
}
