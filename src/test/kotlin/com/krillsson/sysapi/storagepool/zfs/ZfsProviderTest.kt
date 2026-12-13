package com.krillsson.sysapi.storagepool.zfs

import com.krillsson.sysapi.storagepool.StoragePoolDataSource
import com.krillsson.sysapi.storagepool.StoragePoolDeviceRole
import com.krillsson.sysapi.storagepool.StoragePoolKind
import com.krillsson.sysapi.storagepool.StoragePoolState
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class ZfsProviderTest {

    @ParameterizedTest
    @CsvSource(
        "ONLINE, ONLINE",
        "DEGRADED, DEGRADED",
        "FAULTED, FAULTED",
        "SUSPENDED, FAULTED",
        "SPLIT, FAULTED",
        "UNAVAIL, UNAVAIL",
        "OFFLINE, UNAVAIL",
        "REMOVED, UNAVAIL",
        "TRANSITIONING, UNKNOWN",
        "UNKNOWN, UNKNOWN"
    )
    fun `maps the kstat pool state onto the pool state`(kstatState: String, expected: StoragePoolState) {
        // Given / When
        val state = ZfsProvider.deriveState(kstatState)

        // Then
        state shouldBe expected
    }

    @Test
    fun `reports a pool by name with only its state`() {
        // Given
        val reader = mockk<ZfsKstatReader>()
        every { reader.exists() } returns true
        every { reader.readPools() } returns listOf(ZfsKstatPool("tank", "DEGRADED"))
        val zpool = mockk<ZpoolCommand>()
        every { zpool.available() } returns false

        // When
        val pool = ZfsProvider(reader, zpool).pools().single()

        // Then
        pool.id shouldBe "zfs:tank"
        pool.name shouldBe "tank"
        pool.kind shouldBe StoragePoolKind.ZFS
        pool.state shouldBe StoragePoolState.DEGRADED
        pool.statusMessage shouldBe "DEGRADED"
        pool.devices.shouldBeEmpty()
        pool.dataSource shouldBe StoragePoolDataSource.KERNEL_INTERFACE
    }

    @Test
    fun `fills in members, capacity, redundancy and scan from zpool`() {
        // Given
        val reader = mockk<ZfsKstatReader>()
        every { reader.exists() } returns true
        every { reader.readPools() } returns listOf(ZfsKstatPool("hdd-data2", "ONLINE"), ZfsKstatPool("hdd-raidz", "ONLINE"))
        val zpool = mockk<ZpoolCommand>()
        every { zpool.available() } returns true
        every { zpool.status() } returns ZpoolFixtures.TWO_RAIDZ_STATUS
        every { zpool.list() } returns ZpoolFixtures.TWO_RAIDZ_LIST

        // When
        val pool = ZfsProvider(reader, zpool).pools().single { it.name == "hdd-raidz" }

        // Then
        pool.id shouldBe "zfs:hdd-raidz"
        pool.dataSource shouldBe StoragePoolDataSource.COMMAND
        pool.redundancy shouldBe "raidz1"
        pool.sizeBytes shouldBe 79147657330688L
        pool.freeBytes shouldBe 43764602970112L
        pool.devices.map { it.name } shouldContainExactly listOf("sdc1", "sdd1", "sdb1", "sde1")
        pool.devices.map { it.role }.distinct() shouldContainExactly listOf(StoragePoolDeviceRole.DATA)
        pool.devices.first().sizeBytes shouldBe 19791209299968L
        pool.scan.shouldNotBeNull()
    }

    @Test
    fun `falls back to the kstat state when zpool gives nothing usable`() {
        // Given
        val reader = mockk<ZfsKstatReader>()
        every { reader.exists() } returns true
        every { reader.readPools() } returns listOf(ZfsKstatPool("tank", "ONLINE"))
        val zpool = mockk<ZpoolCommand>()
        every { zpool.available() } returns true
        every { zpool.status() } returns "Failed to initialize the libzfs library."

        // When
        val pool = ZfsProvider(reader, zpool).pools().single()

        // Then
        pool.dataSource shouldBe StoragePoolDataSource.KERNEL_INTERFACE
        pool.devices.shouldBeEmpty()
    }

    @Test
    fun `keeps a pool that zpool does not list on its kstat state`() {
        // Given
        val reader = mockk<ZfsKstatReader>()
        every { reader.exists() } returns true
        every { reader.readPools() } returns listOf(ZfsKstatPool("hdd-raidz", "ONLINE"), ZfsKstatPool("other", "DEGRADED"))
        val zpool = mockk<ZpoolCommand>()
        every { zpool.available() } returns true
        every { zpool.status() } returns ZpoolFixtures.TWO_RAIDZ_STATUS
        every { zpool.list() } returns null

        // When
        val pools = ZfsProvider(reader, zpool).pools()

        // Then
        pools.map { it.name } shouldContainExactly listOf("hdd-raidz", "other")
        pools[0].dataSource shouldBe StoragePoolDataSource.COMMAND
        pools[0].sizeBytes shouldBe null
        pools[1].dataSource shouldBe StoragePoolDataSource.KERNEL_INTERFACE
        pools[1].state shouldBe StoragePoolState.DEGRADED
    }

    @Test
    fun `does not run zpool when there are no pools`() {
        // Given
        val reader = mockk<ZfsKstatReader>()
        every { reader.exists() } returns true
        every { reader.readPools() } returns emptyList()
        val zpool = mockk<ZpoolCommand>()

        // When
        val pools = ZfsProvider(reader, zpool).pools()

        // Then
        pools.shouldBeEmpty()
    }
}
