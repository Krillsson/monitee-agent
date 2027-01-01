package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.domain.docker.Health
import com.krillsson.sysapi.core.domain.docker.State
import com.krillsson.sysapi.core.domain.system.Platform
import com.krillsson.sysapi.core.history.series.cpuLoad
import com.krillsson.sysapi.core.metrics.Metrics
import com.krillsson.sysapi.core.monitoring.monitors.SystemdServiceFailedMonitor
import com.krillsson.sysapi.core.monitoring.monitors.UnraidVmRunningMonitor
import com.krillsson.sysapi.core.monitoring.monitors.WindowsServiceRunningMonitor
import com.krillsson.sysapi.docker.ContainerService
import com.krillsson.sysapi.docker.Status
import com.krillsson.sysapi.docker.container
import com.krillsson.sysapi.systemd.SystemDaemonManager
import com.krillsson.sysapi.windows.WindowsManager
import com.krillsson.sysapi.windows.services.WindowsService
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
    private val systemDaemonManager = mockk<SystemDaemonManager>()
    private val windowsManager = mockk<WindowsManager>()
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
        operatingSystemUpdateService = operatingSystemUpdateService,
        systemDaemonManager = systemDaemonManager,
        windowsManager = windowsManager,
        platform = Platform.LINUX
    )

    private fun inputCreator(containerService: ContainerService = mockk(relaxed = true)) = MonitorInputCreator(
        metrics = mockk(relaxed = true),
        containerService = containerService,
        checkService = mockk(relaxed = true),
        byteFormatter = mockk(),
        upsService = mockk(relaxed = true),
        containerUpdateChecker = mockk(relaxed = true),
        storagePoolService = mockk(relaxed = true),
        proxmoxService = proxmoxService,
        unraidVmService = unraidVmService,
        installedSoftwareService = installedSoftwareService,
        operatingSystemUpdateService = operatingSystemUpdateService,
        systemDaemonManager = systemDaemonManager,
        windowsManager = windowsManager,
        platform = Platform.LINUX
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

    private fun systemdService(unit: String, active: String) = SystemCtl.ListServicesOutput.Item(
        active = active,
        description = unit,
        load = "loaded",
        sub = "dead",
        unit = unit
    )

    private fun creatorWith(
        platform: Platform,
        metrics: Metrics = mockk(relaxed = true),
        containerService: ContainerService = mockk(relaxed = true)
    ) = MonitorInputCreator(
        metrics = metrics,
        containerService = containerService,
        checkService = mockk(relaxed = true),
        byteFormatter = mockk(),
        upsService = mockk(relaxed = true),
        containerUpdateChecker = mockk(relaxed = true),
        storagePoolService = mockk(relaxed = true),
        proxmoxService = proxmoxService,
        unraidVmService = unraidVmService,
        installedSoftwareService = installedSoftwareService,
        operatingSystemUpdateService = operatingSystemUpdateService,
        systemDaemonManager = systemDaemonManager,
        windowsManager = windowsManager,
        platform = platform
    )

    @ParameterizedTest
    @EnumSource(value = Platform::class, names = ["LINUX"], mode = EnumSource.Mode.EXCLUDE)
    fun `offers iowait to monitor only on linux`(platform: Platform) {
        // Given
        val metrics = mockk<Metrics>(relaxed = true)
        every { metrics.cpuMetrics().cpuLoad() } returns cpuLoad(ioWaitPercentage = 12.5)

        // When
        val linux = creatorWith(Platform.LINUX, metrics).getMonitorableItemForType(Monitor.Type.CPU_IOWAIT)
        val other = creatorWith(platform, metrics).getMonitorableItemForType(Monitor.Type.CPU_IOWAIT)

        // Then
        linux.single().currentValue shouldBe 12.5f.toFractionalValue()
        other shouldBe emptyList()
    }

    @Test
    fun `offers systemd services to monitor with whether they have failed`() {
        // Given
        every { systemDaemonManager.status() } returns SystemDaemonManager.Status.Available
        every { systemDaemonManager.services() } returns listOf(
            systemdService("nginx.service", "failed"),
            systemdService("backup.service", "inactive")
        )

        // When
        val items = creator.getMonitorableItemForType(Monitor.Type.SYSTEMD_SERVICE_FAILED)

        // Then
        items.map { it.id to it.currentValue } shouldContainExactly listOf(
            "nginx.service" to false.toConditionalValue(),
            "backup.service" to true.toConditionalValue()
        )
    }

    @Test
    fun `does not read systemd services while systemd is unavailable`() {
        // Given
        every { systemDaemonManager.status() } returns SystemDaemonManager.Status.Disabled
        val monitor = SystemdServiceFailedMonitor(
            UUID.randomUUID(),
            MonitorConfig("nginx.service", true.toConditionalValue(), Duration.ZERO)
        )

        // When
        val items = creator.getMonitorableItemForType(Monitor.Type.SYSTEMD_SERVICE_FAILED)
        val services = inputCreator().createInput(listOf(monitor)).systemdServices

        // Then
        items shouldBe emptyList()
        services.shouldBeNull()
        verify(exactly = 0) { systemDaemonManager.services() }
    }

    @Test
    fun `hands windows services to a windows service monitor only where windows is running`() {
        // Given
        val services = listOf(WindowsService("Spooler", "Print Spooler", WindowsService.Type.WIN32_OWN_PROCESS, WindowsService.State.RUNNING, 1))
        every { windowsManager.supportedBySystem() } returnsMany listOf(true, false)
        every { windowsManager.services() } returns services
        val monitor = WindowsServiceRunningMonitor(
            UUID.randomUUID(),
            MonitorConfig("Spooler", true.toConditionalValue(), Duration.ZERO)
        )
        val creator = inputCreator()

        // When
        val onWindows = creator.createInput(listOf(monitor)).windowsServices
        val elsewhere = creator.createInput(listOf(monitor)).windowsServices

        // Then
        onWindows shouldBe services
        elsewhere.shouldBeNull()
    }

    @Test
    fun `offers only containers with a health check to monitor for health`() {
        // Given
        val containerService = mockk<ContainerService>()
        every { containerService.containers() } returns listOf(
            container("a1", "web").copy(health = Health("unhealthy", 3, emptyList())),
            container("b2", "db"),
            container("c3", "cache").copy(state = State.EXITED, health = Health("unhealthy", 1, emptyList()))
        )

        // When
        val items = creatorWith(Platform.LINUX, containerService = containerService)
            .getMonitorableItemForType(Monitor.Type.CONTAINER_HEALTHY)

        // Then
        items.map { it.id to it.currentValue } shouldContainExactly listOf(
            "a1" to false.toConditionalValue(),
            "c3" to true.toConditionalValue()
        )
    }

    @ParameterizedTest
    @EnumSource(
        value = Monitor.Type::class,
        names = ["CONTAINER_RUNNING", "CONTAINER_HEALTHY", "CONTAINER_CPU_LOAD", "CONTAINER_MEMORY_SPACE", "CONTAINER_UPDATE_AVAILABLE"]
    )
    fun `hands the container to every container monitor, and none while docker is unavailable`(type: Monitor.Type) {
        // Given
        val web = container("a1", "web")
        val containerService = mockk<ContainerService>(relaxed = true)
        every { containerService.status } returnsMany listOf(Status.Available, Status.Unavailable(RuntimeException()))
        every { containerService.containersWithIds(listOf("a1")) } returns listOf(web)
        val creator = inputCreator(containerService)
        val monitor = testMonitor(type = type, monitoredItemId = "a1")

        // When
        val available = creator.createInput(listOf(monitor)).containers
        val unavailable = creator.createInput(listOf(monitor)).containers

        // Then
        available shouldBe listOf(web)
        unavailable.shouldBeNull()
    }
}
