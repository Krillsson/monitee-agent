package com.krillsson.sysapi.mqtt

import com.krillsson.sysapi.config.ConnectivityCheckConfiguration
import com.krillsson.sysapi.config.MqttConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.history.series.connectivity
import com.krillsson.sysapi.core.history.series.gpuLoad
import com.krillsson.sysapi.core.metrics.Metrics
import com.krillsson.sysapi.docker.ContainerService
import com.krillsson.sysapi.docker.Status
import com.krillsson.sysapi.proxmox.ProxmoxCluster
import com.krillsson.sysapi.proxmox.ProxmoxGuestKind
import com.krillsson.sysapi.proxmox.ProxmoxGuestStatus
import com.krillsson.sysapi.proxmox.ProxmoxService
import com.krillsson.sysapi.proxmox.ProxmoxSnapshot
import com.krillsson.sysapi.proxmox.guest
import com.krillsson.sysapi.unraid.HOME_ASSISTANT_UUID
import com.krillsson.sysapi.unraid.UnraidVmService
import com.krillsson.sysapi.unraid.UnraidVmState
import com.krillsson.sysapi.unraid.WINDOWS_UUID
import com.krillsson.sysapi.unraid.unraidSnapshot
import com.krillsson.sysapi.unraid.unraidVm
import com.krillsson.sysapi.ups.UpsService
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class MqttEntityCollectorTest {

    private val proxmoxService = mockk<ProxmoxService> { every { snapshot() } returns null }
    private val unraidVmService = mockk<UnraidVmService> { every { snapshot() } returns null }
    private val metrics = mockk<Metrics>(relaxed = true)

    private fun collector(
        proxmoxGuests: Boolean = false,
        unraidVms: Boolean = false,
        connectivityCheckEnabled: Boolean = true
    ): MqttEntityCollector {
        val configFile = mockk<YAMLConfigFile> {
            every { mqtt } returns MqttConfiguration(proxmoxGuests = proxmoxGuests, unraidVms = unraidVms)
            every { connectivityCheck } returns ConnectivityCheckConfiguration(enabled = connectivityCheckEnabled, address = "https://example.com")
        }
        return MqttEntityCollector(
            configFile = configFile,
            metrics = metrics,
            monitorManager = mockk(relaxed = true),
            eventManager = mockk(relaxed = true),
            containerService = mockk<ContainerService> { every { status } returns Status.Disabled },
            containerUpdateChecker = mockk(relaxed = true),
            upsService = mockk<UpsService> { every { status() } returns UpsService.Status.Disabled },
            proxmoxService = proxmoxService,
            unraidVmService = unraidVmService,
            clock = Clock.fixed(Instant.parse("2026-11-11T10:00:00Z"), ZoneOffset.UTC)
        )
    }

    private fun snapshot(cluster: ProxmoxCluster = ProxmoxCluster(name = null, quorate = true, nodeCount = 1)) = ProxmoxSnapshot(
        cluster = cluster,
        nodes = emptyList(),
        guests = listOf(
            guest(100, name = "web"),
            guest(101, name = "web", kind = ProxmoxGuestKind.LXC),
            guest(102, name = "db", status = ProxmoxGuestStatus.STOPPED)
        ),
        storages = emptyList(),
        warnings = emptyList(),
        pveVersion = "9.0.3",
        lastSuccessfulPoll = Instant.parse("2026-11-11T10:00:00Z")
    )

    private fun List<MeasuredEntity>.proxmoxKeys() = map { it.entity.key }.filter { it.startsWith("proxmox_") }

    @Test
    fun `publishes nothing for proxmox while it is unavailable`() {
        // Given
        every { proxmoxService.snapshot() } returns null

        // When
        val entities = collector().collect()

        // Then
        entities.proxmoxKeys().shouldBeEmpty()
    }

    @Test
    fun `counts running guests and leaves out per guest sensors and quorum on a standalone node`() {
        // Given
        every { proxmoxService.snapshot() } returns snapshot()

        // When
        val entities = collector().collect()

        // Then
        entities.proxmoxKeys() shouldContainExactly listOf("proxmox_guests_running", "proxmox_nodes_online")
        entities.single { it.entity.key == "proxmox_guests_running" }.value shouldBe 2
    }

    @Test
    fun `reports a lost quorum as a problem on a cluster`() {
        // Given
        every { proxmoxService.snapshot() } returns snapshot(ProxmoxCluster(name = "homelab", quorate = false, nodeCount = 3))

        // When
        val entities = collector().collect()

        // Then
        entities.single { it.entity.key == "proxmox_quorum" }.value shouldBe "ON"
    }

    @Test
    fun `adds a running sensor per guest, keyed so guests sharing a name stay apart`() {
        // Given
        every { proxmoxService.snapshot() } returns snapshot()

        // When
        val entities = collector(proxmoxGuests = true).collect()

        // Then
        val guests = entities.filter { it.entity.key.startsWith("proxmox_guest_") }
        guests.map { it.entity.key } shouldContainExactly listOf(
            "proxmox_guest_web_100_running",
            "proxmox_guest_web_101_running",
            "proxmox_guest_db_102_running"
        )
        guests.map { it.value } shouldContainExactly listOf("ON", "ON", "OFF")
    }

    private fun List<MeasuredEntity>.unraidKeys() = map { it.entity.key }.filter { it.startsWith("unraid_") }

    private fun unraidVms() = unraidSnapshot(
        unraidVm(HOME_ASSISTANT_UUID, "home-assistant", UnraidVmState.PAUSED),
        unraidVm(WINDOWS_UUID, "Windows 11", UnraidVmState.IDLE)
    )

    @Test
    fun `publishes nothing for unraid while it is unavailable`() {
        // When
        val entities = collector(unraidVms = true).collect()

        // Then
        entities.unraidKeys().shouldBeEmpty()
    }

    @Test
    fun `counts running unraid vms and leaves out per vm sensors unless asked for`() {
        // Given
        every { unraidVmService.snapshot() } returns unraidVms()

        // When
        val entities = collector().collect()

        // Then
        entities.unraidKeys() shouldContainExactly listOf("unraid_vms_running")
        entities.single { it.entity.key == "unraid_vms_running" }.value shouldBe 1
    }

    @Test
    fun `adds a running sensor per unraid vm, counting a paused vm as not running`() {
        // Given
        every { unraidVmService.snapshot() } returns unraidVms()

        // When
        val entities = collector(unraidVms = true).collect()

        // Then
        val vms = entities.filter { it.entity.key.startsWith("unraid_vm_") }
        vms.map { it.entity.key to it.value } shouldContainExactly listOf(
            "unraid_vm_home_assistant_running" to "OFF",
            "unraid_vm_windows_11_running" to "ON"
        )
    }

    @Test
    fun `reports internet connectivity as unknown until the first check has completed`() {
        // Given
        every { metrics.networkMetrics().connectivity() } returns connectivity(connected = null, externalIp = null)

        // When
        val entities = collector().collect()

        // Then
        entities.single { it.entity.key == "connectivity" }.value shouldBe null
    }

    @Test
    fun `leaves out the internet sensor when the connectivity check is disabled`() {
        // Given
        every { metrics.networkMetrics().connectivity() } returns connectivity(connected = null, externalIp = null)

        // When
        val entities = collector(connectivityCheckEnabled = false).collect()

        // Then
        entities.map { it.entity.key } shouldNotContain "connectivity"
    }

    @ParameterizedTest
    @CsvSource("-1, false", "1024, true")
    fun `publishes vram used only when the gpu reports it`(vramUsedBytes: Long, published: Boolean) {
        // Given
        every { metrics.gpuMetrics().gpuLoads() } returns listOf(
            gpuLoad(vramUsedBytes = vramUsedBytes, vramTotalBytes = 268_435_456)
        )

        // When
        val entities = collector().collect()

        // Then
        entities.any { it.entity.key.endsWith("_vram_used") } shouldBe published
    }
}
