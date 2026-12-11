package com.krillsson.sysapi.storagepool.zfs

import com.krillsson.sysapi.storagepool.StoragePoolDeviceRole
import com.krillsson.sysapi.storagepool.StoragePoolDeviceState
import com.krillsson.sysapi.storagepool.StoragePoolScanKind
import com.krillsson.sysapi.storagepool.StoragePoolScanState
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ZpoolOutputParserTest {

    private val utc: ZoneId = ZoneOffset.UTC

    @Test
    fun `reads every pool with its members from zpool status`() {
        // When
        val pools = ZpoolOutputParser.parseStatus(ZpoolFixtures.TWO_RAIDZ_STATUS)
        val raidz = ZpoolOutputParser.devices(pools[1])

        // Then
        pools.map { it.name } shouldContainExactly listOf("hdd-data2", "hdd-raidz")
        pools.map { it.state } shouldContainExactly listOf("ONLINE", "ONLINE")
        raidz.map { it.path } shouldContainExactly listOf("/dev/sdc1", "/dev/sdd1", "/dev/sdb1", "/dev/sde1")
        raidz.map { it.name } shouldContainExactly listOf("sdc1", "sdd1", "sdb1", "sde1")
        raidz.map { it.role }.distinct() shouldContainExactly listOf(StoragePoolDeviceRole.DATA)
        raidz.map { it.state }.distinct() shouldContainExactly listOf(StoragePoolDeviceState.ONLINE)
        raidz.map { it.checksumErrors }.distinct() shouldContainExactly listOf(0L)
        ZpoolOutputParser.redundancy(pools[1]) shouldBe "raidz1"
    }

    @Test
    fun `a pool that was never scrubbed has no scan`() {
        // When
        val pool = ZpoolOutputParser.parseStatus(ZpoolFixtures.TWO_RAIDZ_STATUS).first()

        // Then
        pool.scan.shouldBeNull()
        ZpoolOutputParser.parseScan(pool.scan, utc).shouldBeNull()
    }

    @Test
    fun `reads a running scrub`() {
        // Given
        val pool = ZpoolOutputParser.parseStatus(ZpoolFixtures.TWO_RAIDZ_STATUS)[1]

        // When
        val scan = ZpoolOutputParser.parseScan(pool.scan, utc)!!

        // Then
        scan.kind shouldBe StoragePoolScanKind.SCRUB
        scan.state shouldBe StoragePoolScanState.SCANNING
        scan.percentComplete shouldBe 79.05f
        scan.bytesProcessed shouldBe ZpoolOutputParser.parseSize("24.3T")
        scan.bytesTotal shouldBe ZpoolOutputParser.parseSize("30.7T")
        scan.estimatedSecondsRemaining shouldBe 4 * 3600L + 15
        scan.startedAt shouldBe LocalDateTime.of(2026, 12, 11, 7, 33, 7).toInstant(ZoneOffset.UTC)
        scan.endedAt.shouldBeNull()
    }

    @Test
    fun `sorts members into their roles and reads their state`() {
        // When
        val pool = ZpoolOutputParser.parseStatus(ZpoolFixtures.DEGRADED_STATUS).single()
        val devices = ZpoolOutputParser.devices(pool).associateBy { it.name }

        // Then
        pool.state shouldBe "DEGRADED"
        pool.status shouldBe "One or more devices is currently being resilvered.  The pool will continue to function, possibly in a degraded state."
        devices.keys.toList() shouldContainExactly listOf("sda1", "sdb1", "sdf1", "sdc1", "sdd1", "nvme0n1p4", "nvme0n1p5", "sde1")
        devices.getValue("sda1").role shouldBe StoragePoolDeviceRole.DATA
        devices.getValue("sdb1").state shouldBe StoragePoolDeviceState.FAULTY
        devices.getValue("sdb1").writeErrors shouldBe 12L
        devices.getValue("sdf1").state shouldBe StoragePoolDeviceState.REBUILDING
        devices.getValue("sdd1").state shouldBe StoragePoolDeviceState.MISSING
        devices.getValue("sdd1").path shouldBe "/dev/sdd1"
        devices.getValue("nvme0n1p4").role shouldBe StoragePoolDeviceRole.LOG
        devices.getValue("nvme0n1p5").role shouldBe StoragePoolDeviceRole.CACHE
        devices.getValue("sde1").role shouldBe StoragePoolDeviceRole.SPARE
        devices.getValue("sde1").state shouldBe StoragePoolDeviceState.SPARE
        ZpoolOutputParser.redundancy(pool) shouldBe "2 x mirror"
    }

    @Test
    fun `reads a running resilver`() {
        // Given
        val pool = ZpoolOutputParser.parseStatus(ZpoolFixtures.DEGRADED_STATUS).single()

        // When
        val scan = ZpoolOutputParser.parseScan(pool.scan, utc)!!

        // Then
        scan.kind shouldBe StoragePoolScanKind.RESILVER
        scan.state shouldBe StoragePoolScanState.SCANNING
        scan.percentComplete shouldBe 50f
        scan.bytesProcessed shouldBe ZpoolOutputParser.parseSize("1.00T")
        scan.estimatedSecondsRemaining shouldBe 50 * 60L
        scan.startedAt shouldBe LocalDateTime.of(2025, 12, 1, 10, 0).toInstant(ZoneOffset.UTC)
    }

    @Test
    fun `reads a finished scrub`() {
        // When
        val scan = ZpoolOutputParser.parseScan(
            "scrub repaired 0B in 1 days 02:03:04 with 2 errors on Sun Dec  7 03:24:01 2025",
            utc
        )!!

        // Then
        scan.state shouldBe StoragePoolScanState.FINISHED
        scan.percentComplete shouldBe 100f
        scan.errors shouldBe 2L
        scan.endedAt shouldBe LocalDateTime.of(2025, 12, 7, 3, 24, 1).toInstant(ZoneOffset.UTC)
        scan.estimatedSecondsRemaining.shouldBeNull()
    }

    @Test
    fun `reads a paused and a canceled scrub`() {
        // When
        val paused = ZpoolOutputParser.parseScan(
            "scrub paused since Tue Nov  4 12:00:00 2025 scrub started on Tue Nov  4 10:00:00 2025 " +
                "1.00T / 2.00T scanned, 900G / 2.00T issued 0B repaired, 45.00% done",
            utc
        )!!
        val canceled = ZpoolOutputParser.parseScan("scrub canceled on Tue Nov  4 12:00:00 2025", utc)!!

        // Then
        paused.state shouldBe StoragePoolScanState.PAUSED
        paused.percentComplete shouldBe 45f
        paused.startedAt shouldBe LocalDateTime.of(2025, 11, 4, 10, 0).toInstant(ZoneOffset.UTC)
        canceled.state shouldBe StoragePoolScanState.CANCELED
        canceled.endedAt shouldBe LocalDateTime.of(2025, 11, 4, 12, 0).toInstant(ZoneOffset.UTC)
    }

    @Test
    fun `none requested means no scan`() {
        ZpoolOutputParser.parseScan("none requested", utc).shouldBeNull()
    }

    @Test
    fun `reads pool capacity and member sizes from zpool list`() {
        // When
        val list = ZpoolOutputParser.parseList(ZpoolFixtures.TWO_RAIDZ_LIST)

        // Then
        list.pools.keys shouldContainExactly setOf("hdd-data2", "hdd-raidz")
        list.pools.getValue("hdd-raidz").sizeBytes shouldBe 79147657330688L
        list.pools.getValue("hdd-raidz").allocatedBytes shouldBe 35383054360576L
        list.pools.getValue("hdd-raidz").freeBytes shouldBe 43764602970112L
        list.deviceSizes.getValue("/dev/sdb1") shouldBe 19791209299968L
        list.deviceSizes.getValue("/dev/sdc2") shouldBe 6209447657472L
    }

    @ParameterizedTest
    @CsvSource("0B, 0", "512, 512", "1K, 1024", "1.5M, 1572864", "2T, 2199023255552")
    fun `converts zpool sizes to bytes`(text: String, bytes: Long) {
        ZpoolOutputParser.parseSize(text) shouldBe bytes
    }

    @Test
    fun `finds nothing in an error message`() {
        ZpoolOutputParser.parseStatus("Failed to initialize the libzfs library.").shouldBeEmpty()
        ZpoolOutputParser.parseStatus("no pools available").shouldBeEmpty()
        ZpoolOutputParser.parseList("Failed to initialize the libzfs library.").pools.keys.shouldBeEmpty()
    }
}
