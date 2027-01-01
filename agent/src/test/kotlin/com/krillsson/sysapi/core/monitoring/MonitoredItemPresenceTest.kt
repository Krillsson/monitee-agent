package com.krillsson.sysapi.core.monitoring

import com.krillsson.sysapi.bash.SystemCtl
import com.krillsson.sysapi.core.connectivity.ConnectivityCheckService
import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.history.series.diskLoad
import com.krillsson.sysapi.core.history.series.fileSystemLoad
import com.krillsson.sysapi.core.history.series.gpuLoad
import com.krillsson.sysapi.core.history.series.networkInterfaceLoad
import com.krillsson.sysapi.docker.container
import com.krillsson.sysapi.ups.UpsDevice
import com.krillsson.sysapi.windows.services.WindowsService
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.Clock
import java.time.Duration
import java.util.UUID

class MonitoredItemPresenceTest {

    private val containerId = "a1"

    private fun monitor(type: Monitor.Type, itemId: String?) = testMonitor(type = type, monitoredItemId = itemId)

    private fun withContainers(containers: List<Container>?): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.containers } returns containers
        return input
    }

    private fun nothingRead(): MonitorInput {
        val input = mockk<MonitorInput>()
        every { input.load.diskLoads } returns emptyList()
        every { input.load.networkInterfaceLoads } returns emptyList()
        every { input.load.fileSystemLoads } returns emptyList()
        every { input.load.gpuLoads } returns emptyList()
        every { input.upsDeviceMetrics } returns emptyList()
        every { input.systemdServices } returns emptyList()
        every { input.windowsServices } returns emptyList()
        every { input.containers } returns null
        every { input.proxmoxGuests } returns null
        every { input.unraidVms } returns null
        return input
    }

    private fun onlyOtherItemsRead(): MonitorInput {
        val upsDevice = mockk<UpsDevice.Metrics>()
        every { upsDevice.id } returns "other"
        val systemdService = mockk<SystemCtl.ListServicesOutput.Item>()
        every { systemdService.unit } returns "other"
        val windowsService = mockk<WindowsService>()
        every { windowsService.name } returns "other"
        val input = mockk<MonitorInput>()
        every { input.load.diskLoads } returns listOf(diskLoad())
        every { input.load.networkInterfaceLoads } returns listOf(networkInterfaceLoad())
        every { input.load.fileSystemLoads } returns listOf(fileSystemLoad())
        every { input.load.gpuLoads } returns listOf(gpuLoad())
        every { input.load.processes } returns emptyList()
        every { input.upsDeviceMetrics } returns listOf(upsDevice)
        every { input.systemdServices } returns listOf(systemdService)
        every { input.windowsServices } returns listOf(windowsService)
        every { input.containers } returns emptyList()
        every { input.proxmoxGuests } returns emptyList()
        every { input.unraidVms } returns emptyList()
        return input
    }

    @ParameterizedTest
    @EnumSource(
        value = Monitor.Type::class,
        names = ["PROCESS_MEMORY_SPACE", "PROCESS_CPU_LOAD"],
        mode = EnumSource.Mode.EXCLUDE
    )
    fun `is not missing while its source could not be read`(type: Monitor.Type) {
        // When
        val missing = nothingRead().isItemMissing(monitor(type, "gone"))

        // Then
        missing shouldBe false
    }

    @ParameterizedTest
    @EnumSource(
        value = Monitor.Type::class,
        names = [
            "CONTAINER_RUNNING", "CONTAINER_HEALTHY", "CONTAINER_MEMORY_SPACE", "CONTAINER_CPU_LOAD", "CONTAINER_UPDATE_AVAILABLE",
            "PROXMOX_GUEST_RUNNING", "PROXMOX_GUEST_CPU_LOAD", "PROXMOX_GUEST_MEMORY_USED", "UNRAID_VM_RUNNING",
            "SYSTEMD_SERVICE_FAILED", "WINDOWS_SERVICE_RUNNING", "FILE_SYSTEM_SPACE",
            "DISK_READ_RATE", "DISK_WRITE_RATE", "DISK_TEMPERATURE", "DISK_SMART_HEALTH",
            "NETWORK_UP", "NETWORK_UPLOAD_RATE", "NETWORK_DOWNLOAD_RATE",
            "GPU_VRAM_USAGE", "GPU_TEMPERATURE", "GPU_UTILIZATION",
            "UPS_OPERATING_NORMALLY", "UPS_LOAD_PERCENTAGE", "UPS_LOAD_WATT"
        ]
    )
    fun `is missing once its source is read without it`(type: Monitor.Type) {
        // When
        val missing = onlyOtherItemsRead().isItemMissing(monitor(type, "gone"))

        // Then
        missing shouldBe true
    }

    @ParameterizedTest
    @EnumSource(value = Monitor.Type::class, names = ["PROCESS_MEMORY_SPACE", "PROCESS_CPU_LOAD"])
    fun `is missing once its process has exited`(type: Monitor.Type) {
        // When
        val missing = onlyOtherItemsRead().isItemMissing(monitor(type, "4711"))

        // Then
        missing shouldBe true
    }

    @ParameterizedTest
    @EnumSource(
        value = Monitor.Type::class,
        names = ["CONTAINER_MEMORY_SPACE", "CONTAINER_CPU_LOAD", "CONTAINER_UPDATE_AVAILABLE"]
    )
    fun `is not missing while the container exists without a reading`(type: Monitor.Type) {
        // Given
        val input = withContainers(listOf(container(containerId, "web")))

        // When
        val missing = input.isItemMissing(monitor(type, containerId))

        // Then
        missing shouldBe false
    }

    @ParameterizedTest
    @EnumSource(value = Monitor.Type::class, names = ["CONNECTIVITY", "CHECK_LATENCY", "CHECK_CERTIFICATE_EXPIRY"])
    fun `keeps a restored monitor that has no reading yet`(type: Monitor.Type) {
        // Given
        val itemId = if (type == Monitor.Type.CONNECTIVITY) null else UUID.randomUUID().toString()
        val threshold = if (type == Monitor.Type.CONNECTIVITY) true.toConditionalValue() else 7L.toNumericalValue()
        val monitor = MonitorFactory(Clock.systemUTC())
            .createMonitor(type, UUID.randomUUID(), MonitorConfig(itemId, threshold, Duration.ZERO))
        val input = mockk<MonitorInput>()
        every { input.load.connectivity } returns ConnectivityCheckService.defaultConnectivity
        every { input.checkResults } returns emptyList()
        every { input.checkCertificateResults } returns emptyList()

        // When
        val value = monitor.selectValue(input)

        // Then
        value shouldBe null
        input.isItemMissing(monitor) shouldBe false
    }
}
