package com.krillsson.sysapi.storagepool.zfs

import com.krillsson.sysapi.storagepool.StoragePoolDeviceRole
import com.krillsson.sysapi.storagepool.StoragePoolDeviceState
import com.krillsson.sysapi.storagepool.StoragePoolScan
import com.krillsson.sysapi.storagepool.StoragePoolScanKind
import com.krillsson.sysapi.storagepool.StoragePoolScanState
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One pool from `zpool status -p -P -L`. */
data class ZpoolStatusPool(
    val name: String,
    val state: String,
    val status: String?,
    val scan: String?,
    val rows: List<ZpoolConfigRow>
)

/** One line of the config table. [depth] 0 is the pool itself or a section such as `logs`. */
data class ZpoolConfigRow(
    val name: String,
    val depth: Int,
    val state: String?,
    val readErrors: Long?,
    val writeErrors: Long?,
    val checksumErrors: Long?,
    val note: String?
)

data class ZpoolListPool(
    val sizeBytes: Long?,
    val allocatedBytes: Long?,
    val freeBytes: Long?
)

/** Pool and device sizes from `zpool list -v -H -p -P -L -o name,size,alloc,free`. */
data class ZpoolListOutput(
    val pools: Map<String, ZpoolListPool>,
    val deviceSizes: Map<String, Long>
) {
    companion object {
        val EMPTY = ZpoolListOutput(emptyMap(), emptyMap())
    }
}

data class ZpoolDevice(
    val name: String,
    val path: String?,
    val role: StoragePoolDeviceRole,
    val state: StoragePoolDeviceState,
    val readErrors: Long?,
    val writeErrors: Long?,
    val checksumErrors: Long?
)

object ZpoolOutputParser {

    private val FIELD = Regex("""^\s*([a-z]+):\s?(.*)$""")
    private val CONFIG_ROW = Regex("""^\t( *)(\S+)(?:\s+(\S+))?(?:\s+(\S+)\s+(\S+)\s+(\S+))?(?:\s+(.+))?$""")
    private val GROUP_SUFFIX = Regex("""-\d+$""")
    private val SECTIONS = mapOf(
        "logs" to StoragePoolDeviceRole.LOG,
        "cache" to StoragePoolDeviceRole.CACHE,
        "spares" to StoragePoolDeviceRole.SPARE,
        "special" to StoragePoolDeviceRole.SPECIAL,
        "dedup" to StoragePoolDeviceRole.SPECIAL
    )

    // ctime() style, as zpool prints it: "Fri Dec 11 07:33:07 2026", "Sun Dec  8 03:24:01 2026"
    private val ZPOOL_TIME = DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss yyyy", Locale.ENGLISH)
    private val ZPOOL_TIME_IN_TEXT = Regex("""[A-Z][a-z]{2} [A-Z][a-z]{2} +\d{1,2} \d{2}:\d{2}:\d{2} \d{4}""")

    fun parseStatus(output: String): List<ZpoolStatusPool> {
        val pools = mutableListOf<ZpoolStatusPool>()
        var fields = linkedMapOf<String, StringBuilder>()
        var rows = mutableListOf<ZpoolConfigRow>()
        var lastField: String? = null
        var inConfig = false

        fun finish() {
            val name = fields["pool"]?.toString()?.trim()
            val state = fields["state"]?.toString()?.trim()
            if (!name.isNullOrEmpty() && !state.isNullOrEmpty()) {
                pools += ZpoolStatusPool(
                    name = name,
                    state = state,
                    status = fields["status"]?.toString()?.trim()?.ifEmpty { null },
                    scan = fields["scan"]?.toString()?.trim()?.ifEmpty { null },
                    rows = rows.toList()
                )
            }
            fields = linkedMapOf()
            rows = mutableListOf()
            lastField = null
            inConfig = false
        }

        for (line in output.lines()) {
            val field = FIELD.matchEntire(line)
            when {
                field != null && !line.startsWith("\t") -> {
                    val (key, value) = field.destructured
                    if (key == "pool") finish()
                    inConfig = key == "config"
                    fields[key] = StringBuilder(value.trim())
                    lastField = key
                }

                inConfig && line.startsWith("\t") -> {
                    parseConfigRow(line)?.let { rows += it }
                }

                line.startsWith("\t") && lastField != null -> {
                    fields[lastField]?.append(' ')?.append(line.trim())
                }

                line.isBlank() -> lastField = null
            }
        }
        finish()
        return pools
    }

    private fun parseConfigRow(line: String): ZpoolConfigRow? {
        val match = CONFIG_ROW.matchEntire(line.trimEnd()) ?: return null
        val (indent, name, state, read, write, checksum, note) = match.destructured
        if (name == "NAME" && state == "STATE") {
            return null
        }
        return ZpoolConfigRow(
            name = name,
            depth = indent.length / 2,
            state = state.ifEmpty { null },
            readErrors = read.toLongOrNull(),
            writeErrors = write.toLongOrNull(),
            checksumErrors = checksum.toLongOrNull(),
            note = note.trim().ifEmpty { null }
        )
    }

    fun parseList(output: String): ZpoolListOutput {
        val pools = mutableMapOf<String, ZpoolListPool>()
        val deviceSizes = mutableMapOf<String, Long>()
        for (line in output.lines()) {
            if (line.isBlank()) continue
            val columns = line.trimStart('\t').split('\t')
            if (columns.size < 4) continue
            val (name, size, allocated, free) = columns
            if (!line.startsWith("\t")) {
                pools[name] = ZpoolListPool(size.toLongOrNull(), allocated.toLongOrNull(), free.toLongOrNull())
            } else {
                size.toLongOrNull()?.let { deviceSizes[name] = it }
            }
        }
        return ZpoolListOutput(pools, deviceSizes)
    }

    /** Leaf devices with their role. Group vdevs (raidz1-0, mirror-0, replacing-1) are left out. */
    fun devices(pool: ZpoolStatusPool): List<ZpoolDevice> {
        val rows = pool.rows
        var role = StoragePoolDeviceRole.DATA
        val devices = mutableListOf<ZpoolDevice>()
        rows.forEachIndexed { index, row ->
            if (row.depth == 0) {
                role = SECTIONS[row.name] ?: StoragePoolDeviceRole.DATA
                return@forEachIndexed
            }
            val hasChildren = rows.getOrNull(index + 1)?.let { it.depth > row.depth } ?: false
            if (hasChildren) {
                return@forEachIndexed
            }
            val wasPath = row.note?.let { Regex("""was (/\S+)""").find(it)?.groupValues?.get(1) }
            val path = if (row.name.startsWith("/")) row.name else wasPath
            devices += ZpoolDevice(
                name = path?.substringAfterLast('/') ?: row.name,
                path = path,
                role = role,
                state = deviceState(row, role),
                readErrors = row.readErrors,
                writeErrors = row.writeErrors,
                checksumErrors = row.checksumErrors
            )
        }
        return devices
    }

    fun deviceState(row: ZpoolConfigRow, role: StoragePoolDeviceRole): StoragePoolDeviceState {
        if (row.note?.contains("resilvering") == true) {
            return StoragePoolDeviceState.REBUILDING
        }
        return when (row.state) {
            "ONLINE" -> StoragePoolDeviceState.ONLINE
            "AVAIL", "INUSE" -> StoragePoolDeviceState.SPARE
            "DEGRADED", "FAULTED" -> StoragePoolDeviceState.FAULTY
            "OFFLINE", "UNAVAIL", "REMOVED" -> StoragePoolDeviceState.MISSING
            null -> if (role == StoragePoolDeviceRole.SPARE) StoragePoolDeviceState.SPARE else StoragePoolDeviceState.UNKNOWN
            else -> StoragePoolDeviceState.UNKNOWN
        }
    }

    /** "raidz1", "2 x mirror", "stripe", or several of those joined when the data vdevs differ. */
    fun redundancy(pool: ZpoolStatusPool): String? {
        val rows = pool.rows
        var inData = false
        val types = mutableListOf<String>()
        rows.forEachIndexed { index, row ->
            if (row.depth == 0) {
                inData = row.name == pool.name
                return@forEachIndexed
            }
            if (!inData || row.depth != 1) return@forEachIndexed
            val hasChildren = rows.getOrNull(index + 1)?.let { it.depth > row.depth } ?: false
            types += if (hasChildren) row.name.replace(GROUP_SUFFIX, "") else "stripe"
        }
        if (types.isEmpty()) return null
        return types.groupingBy { it }.eachCount().entries.joinToString(", ") { (type, count) ->
            if (count > 1 && type != "stripe") "$count x $type" else type
        }
    }

    fun parseScan(scan: String?, zone: ZoneId = ZoneId.systemDefault()): StoragePoolScan? {
        if (scan.isNullOrBlank() || scan.startsWith("none requested")) return null
        val kind = when {
            scan.startsWith("resilver") -> StoragePoolScanKind.RESILVER
            scan.startsWith("scrub") -> StoragePoolScanKind.SCRUB
            else -> return null
        }
        val state = when {
            "in progress" in scan -> StoragePoolScanState.SCANNING
            "paused" in scan -> StoragePoolScanState.PAUSED
            "canceled" in scan -> StoragePoolScanState.CANCELED
            else -> StoragePoolScanState.FINISHED
        }
        val times = ZPOOL_TIME_IN_TEXT.findAll(scan).mapNotNull { parseTime(it.value, zone) }.toList()
        val issued = Regex("""(\S+) / (\S+) issued""").find(scan)
            ?: Regex("""(\S+) / (\S+) scanned""").find(scan)
        return StoragePoolScan(
            kind = kind,
            state = state,
            percentComplete = Regex("""([\d.]+)% done""").find(scan)?.groupValues?.get(1)?.toFloatOrNull()
                ?: if (state == StoragePoolScanState.FINISHED) 100f else null,
            bytesProcessed = issued?.groupValues?.get(1)?.let(::parseSize),
            bytesTotal = issued?.groupValues?.get(2)?.let(::parseSize),
            startedAt = when (state) {
                StoragePoolScanState.SCANNING -> times.firstOrNull()
                StoragePoolScanState.PAUSED -> times.getOrNull(1)
                else -> null
            },
            endedAt = when (state) {
                StoragePoolScanState.FINISHED, StoragePoolScanState.CANCELED -> times.lastOrNull()
                else -> null
            },
            estimatedSecondsRemaining = parseRemaining(scan),
            errors = Regex("""with (\d+) errors""").find(scan)?.groupValues?.get(1)?.toLongOrNull()
        )
    }

    private fun parseTime(text: String, zone: ZoneId): Instant? {
        return try {
            LocalDateTime.parse(text.replace(Regex(" +"), " "), ZPOOL_TIME).atZone(zone).toInstant()
        } catch (e: DateTimeException) {
            null
        }
    }

    private fun parseRemaining(scan: String): Long? {
        val match = Regex("""(?:(\d+) days? )?(\d+):(\d{2}):(\d{2}) to go""").find(scan) ?: return null
        val (days, hours, minutes, seconds) = match.destructured
        return (days.toLongOrNull() ?: 0) * 86_400 + hours.toLong() * 3_600 + minutes.toLong() * 60 + seconds.toLong()
    }

    /** "30.7T", "468M", "0B" or an exact byte count. Units are powers of 1024, like zpool prints them. */
    fun parseSize(text: String): Long? {
        text.toLongOrNull()?.let { return it }
        val match = Regex("""^([\d.]+)([BKMGTPE])$""").matchEntire(text) ?: return null
        val (number, unit) = match.destructured
        val exponent = "BKMGTPE".indexOf(unit)
        val value = number.toDoubleOrNull() ?: return null
        return (value * Math.pow(1024.0, exponent.toDouble())).toLong()
    }
}
