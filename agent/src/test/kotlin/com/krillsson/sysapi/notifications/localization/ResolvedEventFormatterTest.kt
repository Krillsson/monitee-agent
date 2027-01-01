package com.krillsson.sysapi.notifications.localization

import com.krillsson.sysapi.core.check.CheckService
import com.krillsson.sysapi.core.check.TcpCheck
import com.krillsson.sysapi.core.domain.event.EventSeverity
import com.krillsson.sysapi.core.monitoring.Monitor
import com.krillsson.sysapi.core.monitoring.MonitoredValue
import com.krillsson.sysapi.notifications.Notification
import com.krillsson.sysapi.proxmox.ProxmoxService
import com.krillsson.sysapi.proxmox.guest
import com.krillsson.sysapi.unraid.UnraidVmService
import com.krillsson.sysapi.unraid.WINDOWS_UUID
import com.krillsson.sysapi.unraid.unraidVm
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ResolvedEventFormatterTest {

    private val checkService: CheckService = mockk()
    private val proxmoxService: ProxmoxService = mockk {
        every { guest("100") } returns guest(100, name = "web01")
    }
    private val unraidVmService: UnraidVmService = mockk {
        every { vm(WINDOWS_UUID) } returns unraidVm(name = "Windows 11")
    }
    private val formatter = ResolvedEventFormatter(
        MonitoredValueFormatter(mockk(), mockk()),
        DurationFormatter(),
        CheckEventFormatter(checkService),
        StoragePoolEventFormatter(mockk()),
        ProxmoxEventFormatter(proxmoxService),
        UnraidEventFormatter(unraidVmService),
        ContainerHealthEventFormatter(mockk())
    )

    private val checkId: UUID = UUID.fromString("11111111-2222-3333-4444-555555555555")

    private fun resolvedEvent(monitoredItemId: String?) = Notification.ResolvedEvent(
        id = UUID.randomUUID(),
        monitorId = UUID.randomUUID(),
        monitoredItemId = monitoredItemId,
        monitorType = Monitor.Type.WEBSERVER_UP,
        startTime = Instant.parse("2026-08-18T10:00:00Z"),
        endTime = Instant.parse("2026-08-18T10:05:00Z"),
        threshold = MonitoredValue.ConditionalValue(true),
        startValue = MonitoredValue.ConditionalValue(false),
        endValue = MonitoredValue.ConditionalValue(true),
        severity = EventSeverity.CRITICAL
    )

    @Test
    fun `delegates the webserver up description to the check event formatter`() {
        // Given
        every { checkService.getById(checkId) } returns TcpCheck(
            id = checkId,
            name = "nas.lan",
            enabled = true,
            intervalSeconds = 60,
            timeoutSeconds = 20,
            host = "nas.lan",
            port = 445
        )

        // When
        val description = formatter.formatResolvedEventDescription(resolvedEvent(checkId.toString()))

        // Then
        description shouldBe "nas.lan is passing its check again after 5 minutes"
    }

    @Test
    fun `names a proxmox guest that is running again`() {
        // Given
        val notification = resolvedEvent("100").copy(
            monitorType = Monitor.Type.PROXMOX_GUEST_RUNNING,
            startValue = MonitoredValue.ConditionalValue(false),
            endValue = MonitoredValue.ConditionalValue(true)
        )

        // When
        val title = formatter.formatResolvedEventTitle(notification, "server")
        val description = formatter.formatResolvedEventDescription(notification)

        // Then
        title shouldBe "Proxmox guest running again on server"
        description shouldBe "web01 (100) is running again after 5 minutes"
    }

    @Test
    fun `names an unraid vm that is running again`() {
        // Given
        val notification = resolvedEvent(WINDOWS_UUID).copy(
            monitorType = Monitor.Type.UNRAID_VM_RUNNING,
            startValue = MonitoredValue.ConditionalValue(false),
            endValue = MonitoredValue.ConditionalValue(true)
        )

        // When
        val title = formatter.formatResolvedEventTitle(notification, "server")
        val description = formatter.formatResolvedEventDescription(notification)

        // Then
        title shouldBe "Unraid VM running again on server"
        description shouldBe "Windows 11 is running again after 5 minutes"
    }
}
