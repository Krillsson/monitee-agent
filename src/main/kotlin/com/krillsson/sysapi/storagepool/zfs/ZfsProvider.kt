package com.krillsson.sysapi.storagepool.zfs

import com.google.common.base.Supplier
import com.google.common.base.Suppliers
import com.krillsson.sysapi.storagepool.StoragePool
import com.krillsson.sysapi.storagepool.StoragePoolDataSource
import com.krillsson.sysapi.storagepool.StoragePoolDevice
import com.krillsson.sysapi.storagepool.StoragePoolKind
import com.krillsson.sysapi.storagepool.StoragePoolProvider
import com.krillsson.sysapi.storagepool.StoragePoolState
import com.krillsson.sysapi.util.logger
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

/**
 * Pool state always comes from /proc/spl/kstat/zfs, which needs nothing but the kernel module.
 * When the zpool command is there and answers, members, capacity, redundancy and scrub/resilver
 * progress are filled in from `zpool status` and `zpool list`. Otherwise the pool is reported
 * with its state only, as before.
 */
@Component
class ZfsProvider(
    private val kstatReader: ZfsKstatReader = ZfsKstatReader(),
    private val zpool: ZpoolCommand = ZpoolCommand()
) : StoragePoolProvider {

    companion object {
        private const val CACHE_SECONDS = 5L

        fun deriveState(kstatState: String): StoragePoolState {
            return when (kstatState) {
                "ONLINE" -> StoragePoolState.ONLINE
                "DEGRADED" -> StoragePoolState.DEGRADED
                "FAULTED", "SUSPENDED", "SPLIT" -> StoragePoolState.FAULTED
                "UNAVAIL", "OFFLINE", "REMOVED" -> StoragePoolState.UNAVAIL
                else -> StoragePoolState.UNKNOWN
            }
        }
    }

    private val logger by logger()

    @Volatile
    private var warnedAboutZpool = false

    // pools() runs for every query and monitor check, and poolById() calls it again per pool
    private val commandPools: Supplier<Map<String, StoragePool>> =
        Suppliers.memoizeWithExpiration({ readCommandPools() }, CACHE_SECONDS, TimeUnit.SECONDS)

    override fun supported(): Boolean = kstatReader.exists()

    override fun pools(): List<StoragePool> {
        if (!supported()) {
            return emptyList()
        }
        val pools = kstatReader.readPools()
        if (pools.isEmpty()) {
            return emptyList()
        }
        val detailed = commandPools.get()
        return pools.map { pool -> detailed[pool.name] ?: toStoragePool(pool) }
    }

    private fun toStoragePool(pool: ZfsKstatPool): StoragePool {
        return StoragePool(
            id = "zfs:${pool.name}",
            name = pool.name,
            kind = StoragePoolKind.ZFS,
            state = deriveState(pool.state),
            statusMessage = pool.state,
            redundancy = null,
            sizeBytes = null,
            allocatedBytes = null,
            freeBytes = null,
            devices = emptyList(),
            scan = null,
            dataSource = StoragePoolDataSource.KERNEL_INTERFACE
        )
    }

    private fun readCommandPools(): Map<String, StoragePool> {
        if (!zpool.available()) {
            return emptyMap()
        }
        val parsed = zpool.status()?.let(ZpoolOutputParser::parseStatus).orEmpty()
        if (parsed.isEmpty()) {
            if (!warnedAboutZpool) {
                warnedAboutZpool = true
                logger.warn("zpool status returned no pools, reporting ZFS pool state only. In Docker, pass /dev/zfs and /etc/hostid to the container")
            }
            return emptyMap()
        }
        val sizes = zpool.list()?.let(ZpoolOutputParser::parseList) ?: ZpoolListOutput.EMPTY
        return parsed.associate { it.name to toStoragePool(it, sizes) }
    }

    private fun toStoragePool(pool: ZpoolStatusPool, sizes: ZpoolListOutput): StoragePool {
        val capacity = sizes.pools[pool.name]
        return StoragePool(
            id = "zfs:${pool.name}",
            name = pool.name,
            kind = StoragePoolKind.ZFS,
            state = deriveState(pool.state),
            statusMessage = pool.status ?: pool.state,
            redundancy = ZpoolOutputParser.redundancy(pool),
            sizeBytes = capacity?.sizeBytes,
            allocatedBytes = capacity?.allocatedBytes,
            freeBytes = capacity?.freeBytes,
            devices = ZpoolOutputParser.devices(pool).map { device ->
                StoragePoolDevice(
                    id = device.name,
                    name = device.name,
                    path = device.path,
                    role = device.role,
                    state = device.state,
                    readErrors = device.readErrors,
                    writeErrors = device.writeErrors,
                    checksumErrors = device.checksumErrors,
                    sizeBytes = device.path?.let { sizes.deviceSizes[it] }
                )
            },
            scan = ZpoolOutputParser.parseScan(pool.scan),
            dataSource = StoragePoolDataSource.COMMAND
        )
    }
}
