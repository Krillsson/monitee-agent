package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.core.monitoring.monitors.UnraidVmRunningMonitor
import com.krillsson.sysapi.proxmox.ProxmoxGuestStatus
import com.krillsson.sysapi.proxmox.ProxmoxService
import com.krillsson.sysapi.proxmox.guest
import com.krillsson.sysapi.softwareupdates.InstalledSoftwareService
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdate
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateService
import com.krillsson.sysapi.core.monitoring.monitors.OperatingSystemUpdateAvailableMonitor
import com.krillsson.sysapi.core.monitoring.monitors.UpdatesAvailableMonitor
import com.krillsson.sysapi.softwareupdates.UpdateClassification
import com.krillsson.sysapi.softwareupdates.listedUpdates
import com.krillsson.sysapi.softwareupdates.softwareUpdate
import com.krillsson.sysapi.core.monitoring.monitors.SecurityUpdatesAvailableMonitor
import com.krillsson.sysapi.unraid.HOME_ASSISTANT_UUID
import com.krillsson.sysapi.unraid.UnraidVm
import com.krillsson.sysapi.unraid.UnraidVmService
import com.krillsson.sysapi.unraid.UnraidVmState
import com.krillsson.sysapi.unraid.WINDOWS_UUID
import com.krillsson.sysapi.unraid.unraidVm
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.Duration
import java.util.UUID

class MonitorInputCreatorTest {

    private val proxmoxService = mockk<ProxmoxService>()
    private val unraidVmService = mockk<UnraidVmService>()
    private val installedSoftwareService = mockk<InstalledSoftwareService>()
    private val operatingSystemUpdateService = mockk<OperatingSystemUpdateService>()
    private val creator = MonitorInputCreator(
        metrics = mockk(),
        containerService = mockk(),
        checkService = mockk(),
        byteFormatter = mockk(),
        upsService = mockk(),
        containerUpdateChecker = mockk(),
        storagePoolService = mockk(),
        proxmoxService = proxmoxService,
        unraidVmService = unraidVmService,
        installedSoftwareService = installedSoftwareService,
        operatingSystemUpdateService = operatingSystemUpdateService
    )

    private fun inputCreator() = MonitorInputCreator(
        metrics = mockk(relaxed = true),
        containerService = mockk(relaxed = true),
        checkService = mockk(relaxed = true),
        byteFormatter = mockk(),
        upsService = mockk(relaxed = true),
        containerUpdateChecker = mockk(relaxed = true),
        storagePoolService = mockk(relaxed = true),
        proxmoxService = proxmoxService,
        unraidVmService = unraidVmService,
        installedSoftwareService = installedSoftwareService,
        operatingSystemUpdateService = operatingSystemUpdateService
    )

    private val unraidVmMonitor = UnraidVmRunningMonitor(
        UUID.randomUUID(),
        MonitorConfig(WINDOWS_UUID, true.toConditionalValue(), Duration.ZERO)
    )

    @ParameterizedTest
    @EnumSource(value = Monitor.Type::class, names = ["PROXMOX_GUEST_RUNNING", "PROXMOX_GUEST_CPU_LOAD", "PROXMOX_GUEST_MEMORY_USED"])
    fun `offers proxmox guests to monitor but not templates`(type: Monitor.Type) {
        // Given
        every { proxmoxService.guests() } returns listOf(guest(100), guest(9000, status = ProxmoxGuestStatus.STOPPED, template = true))

        // When
        val items = creator.getMonitorableItemForType(type)

        // Then
        items.map { it.id } shouldContainExactly listOf("100")
    }

    @Test
    fun `reads the value each proxmox guest monitor watches`() {
        // Given
        every { proxmoxService.guests() } returns listOf(guest(100))

        // When
        val running = creator.getMonitorableItemForType(Monitor.Type.PROXMOX_GUEST_RUNNING).single()
        val cpu = creator.getMonitorableItemForType(Monitor.Type.PROXMOX_GUEST_CPU_LOAD).single()
        val memory = creator.getMonitorableItemForType(Monitor.Type.PROXMOX_GUEST_MEMORY_USED).single()

        // Then
        (running.maxValue to running.currentValue) shouldBe (true.toConditionalValue() to true.toConditionalValue())
        (cpu.maxValue to cpu.currentValue) shouldBe (100f.toFractionalValue() to 25f.toFractionalValue())
        (memory.maxValue to memory.currentValue) shouldBe (1024L.toNumericalValue() to 512L.toNumericalValue())
    }

    @Test
    fun `offers unraid vms to monitor with whether they run`() {
        // Given
        every { unraidVmService.vms() } returns listOf(
            unraidVm(HOME_ASSISTANT_UUID, "home-assistant", UnraidVmState.PAUSED),
            unraidVm(WINDOWS_UUID, "Windows 11", UnraidVmState.RUNNING)
        )

        // When
        val items = creator.getMonitorableItemForType(Monitor.Type.UNRAID_VM_RUNNING)

        // Then
        items.map { Triple(it.id, it.name, it.currentValue) } shouldContainExactly listOf(
            Triple(HOME_ASSISTANT_UUID, "home-assistant", false.toConditionalValue()),
            Triple(WINDOWS_UUID, "Windows 11", true.toConditionalValue())
        )
    }

    @Test
    fun `hands the unraid vms to an unraid monitor, and none while they could not be read`() {
        // Given
        val vms = listOf(unraidVm())
        every { unraidVmService.monitorableVms() } returnsMany listOf<List<UnraidVm>?>(vms, null)
        val creator = inputCreator()

        // When
        val readable = creator.createInput(listOf(unraidVmMonitor)).unraidVms
        val unreadable = creator.createInput(listOf(unraidVmMonitor)).unraidVms

        // Then
        readable shouldBe vms
        unreadable.shouldBeNull()
    }

    @Test
    fun `does not ask unraid for vms without an unraid monitor`() {
        // When
        val vms = inputCreator().createInput(emptyList()).unraidVms

        // Then
        vms.shouldBeNull()
        verify(exactly = 0) { unraidVmService.monitorableVms() }
    }

    @Test
    fun `offers the host's security updates to monitor with whether any are pending`() {
        // Given
        every { installedSoftwareService.listedUpdates() } returns listedUpdates(
            softwareUpdate("openssl"),
            softwareUpdate("curl", classification = UpdateClassification.OTHER)
        )

        // When
        val item = creator.getMonitorableItemForType(Monitor.Type.SECURITY_UPDATES_AVAILABLE).single()

        // Then
        (item.id to item.currentValue) shouldBe (null to false.toConditionalValue())
        item.description shouldBe "1 of 2 available updates are security updates"
    }

    @Test
    fun `offers no security update monitor where updates can't be listed`() {
        // Given
        every { installedSoftwareService.listedUpdates() } returns null

        // When
        val items = creator.getMonitorableItemForType(Monitor.Type.SECURITY_UPDATES_AVAILABLE)

        // Then
        items shouldBe emptyList()
    }

    @Test
    fun `reads the updates only for a security update monitor`() {
        // Given
        val updates = listedUpdates(softwareUpdate())
        every { installedSoftwareService.listedUpdates() } returns updates
        val monitor = SecurityUpdatesAvailableMonitor(UUID.randomUUID(), MonitorConfig(null, true.toConditionalValue(), Duration.ZERO))
        val creator = inputCreator()

        // When
        val withoutMonitor = creator.createInput(emptyList()).softwareUpdates
        val withMonitor = creator.createInput(listOf(monitor)).softwareUpdates

        // Then
        withoutMonitor.shouldBeNull()
        withMonitor shouldBe updates
        verify(exactly = 1) { installedSoftwareService.listedUpdates() }
    }

    @Test
    fun `offers any pending update to monitor`() {
        // Given
        every { installedSoftwareService.listedUpdates() } returns listedUpdates(softwareUpdate(classification = UpdateClassification.UNKNOWN))

        // When
        val item = creator.getMonitorableItemForType(Monitor.Type.UPDATES_AVAILABLE).single()

        // Then
        (item.id to item.currentValue) shouldBe (null to false.toConditionalValue())
    }

    @Test
    fun `offers the operating system update to monitor only once it has been checked`() {
        // Given
        val update = OperatingSystemUpdate("7.1.4", "7.4.1", isUpdateAvailable = true, releaseNotesUrl = null, checkedAt = START_OF_TIME)
        every { operatingSystemUpdateService.checkedUpdate() } returnsMany listOf(update, null)

        // When
        val checked = creator.getMonitorableItemForType(Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE)
        val unchecked = creator.getMonitorableItemForType(Monitor.Type.OPERATING_SYSTEM_UPDATE_AVAILABLE)

        // Then
        checked.single().description shouldBe "7.1.4 installed, 7.4.1 is the latest"
        checked.single().currentValue shouldBe false.toConditionalValue()
        unchecked shouldBe emptyList()
    }

    @Test
    fun `hands the updates to an updates monitor and the release to an operating system monitor`() {
        // Given
        val updates = listedUpdates(softwareUpdate())
        val release = OperatingSystemUpdate("7.1.4", "7.1.4", isUpdateAvailable = false, releaseNotesUrl = null, checkedAt = START_OF_TIME)
        every { installedSoftwareService.listedUpdates() } returns updates
        every { operatingSystemUpdateService.checkedUpdate() } returns release
        val config = MonitorConfig<MonitoredValue.ConditionalValue>(null, true.toConditionalValue(), Duration.ZERO)
        val creator = inputCreator()

        // When
        val input = creator.createInput(
            listOf(UpdatesAvailableMonitor(UUID.randomUUID(), config), OperatingSystemUpdateAvailableMonitor(UUID.randomUUID(), config))
        )

        // Then
        input.softwareUpdates shouldBe updates
        input.operatingSystemUpdate shouldBe release
    }
}
