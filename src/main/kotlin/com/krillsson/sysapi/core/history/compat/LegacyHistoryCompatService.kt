package com.krillsson.sysapi.core.history.compat

import com.krillsson.sysapi.core.domain.docker.BlockIOUsage
import com.krillsson.sysapi.core.domain.docker.ContainerMetrics
import com.krillsson.sysapi.core.domain.docker.ContainerMetricsHistoryEntry
import com.krillsson.sysapi.core.domain.docker.CpuUsage
import com.krillsson.sysapi.core.domain.docker.MemoryUsage
import com.krillsson.sysapi.core.domain.docker.NetworkUsage
import com.krillsson.sysapi.core.domain.docker.ThrottlingData
import com.krillsson.sysapi.core.history.series.MetricHistoryService
import com.krillsson.sysapi.core.history.series.MetricId
import com.krillsson.sysapi.core.history.series.MetricResolution
import com.krillsson.sysapi.core.history.series.MetricSeriesBucketEntity
import com.krillsson.sysapi.core.history.series.MetricSeriesBucketRepository
import com.krillsson.sysapi.core.history.series.MetricSeriesBuckets
import com.krillsson.sysapi.ups.UpsDevice
import com.krillsson.sysapi.ups.UpsMetricsHistoryEntry
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID

private typealias BucketQuery = (MetricResolution, Instant, Instant) -> List<MetricSeriesBucketEntity>

@Component
class LegacyHistoryCompatService(
    private val seriesRepository: MetricSeriesBucketRepository,
    private val metricHistoryService: MetricHistoryService
) {

    fun systemHistory(from: Instant, to: Instant): List<SystemHistoryPoint> =
        snapshots(from, to) { resolution, rangeFrom, rangeTo ->
            seriesRepository
                .findByResolutionAndMetricInAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                    resolution,
                    SeriesEntryBuilder.systemMetrics,
                    rangeFrom,
                    rangeTo
                )
        }.map { (timestamp, snapshot) -> SeriesEntryBuilder.systemPoint(timestamp, snapshot) }

    fun containerHistory(containerId: String, from: Instant, to: Instant): List<ContainerMetricsHistoryEntry> =
        snapshots(from, to, itemQuery(containerId))
            .filter { (_, snapshot) -> snapshot.flag(MetricId.CONTAINER_RUNNING, containerId) == true }
            .map { (timestamp, snapshot) ->
                ContainerMetricsHistoryEntry(
                    containerId = containerId,
                    timestamp = timestamp,
                    metrics = snapshot.containerMetrics(containerId)
                )
            }

    fun upsHistory(id: String, from: Instant, to: Instant): List<UpsMetricsHistoryEntry> =
        snapshots(from, to, itemQuery(id))
            .mapNotNull { (timestamp, snapshot) ->
                snapshot.flag(MetricId.UPS_OPERATING_NORMALLY, id)?.let { operatingNormally ->
                    UpsMetricsHistoryEntry(
                        id = id,
                        timestamp = timestamp,
                        metrics = snapshot.upsMetrics(id, operatingNormally)
                    )
                }
            }

    private fun itemQuery(itemId: String): BucketQuery = { resolution, from, to ->
        seriesRepository
            .findByResolutionAndItemIdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                resolution,
                itemId,
                from,
                to
            )
    }

    private fun snapshots(from: Instant, to: Instant, query: BucketQuery): List<Pair<Instant, SeriesSnapshot>> =
        bucketsAt(resolutionFor(from, to), from, to, query)
            .groupBy { it.bucketStart }
            .toSortedMap()
            .map { (timestamp, buckets) -> timestamp to SeriesSnapshot(buckets) }

    // Raw samples are taken at two intervals, so a raw timestamp holds either the fast or the slow
    // metrics and never a whole entry. Five minutes is the finest resolution that has both.
    private fun resolutionFor(from: Instant, to: Instant): MetricResolution =
        when (val resolution = metricHistoryService.resolutionFor(from, to)) {
            MetricResolution.RAW -> MetricResolution.FIVE_MINUTE
            else -> resolution
        }

    private fun bucketsAt(
        resolution: MetricResolution,
        from: Instant,
        to: Instant,
        query: BucketQuery
    ): List<MetricSeriesBucketEntity> {
        val stored = if (from.isBefore(to)) query(resolution, from, to) else emptyList()
        val tailFrom = stored
            .maxOfOrNull { MetricSeriesBuckets.endOf(it.bucketStart, resolution) }
            ?.coerceAtLeast(from)
            ?: from
        val finer = MetricSeriesBuckets.below(resolution)
        return when {
            finer == null || !tailFrom.isBefore(to) -> stored
            else -> stored + bucketsAt(finer, tailFrom, to, query).mergedInto(resolution)
        }
    }

    private fun List<MetricSeriesBucketEntity>.mergedInto(resolution: MetricResolution): List<MetricSeriesBucketEntity> =
        groupBy { Triple(it.metric, it.itemId, MetricSeriesBuckets.startOf(it.bucketStart, resolution)) }
            .map { (key, buckets) ->
                val (metric, itemId, bucketStart) = key
                val summary = MetricSeriesBuckets.merge(buckets)
                MetricSeriesBucketEntity(
                    id = UUID.randomUUID(),
                    metric = metric,
                    itemId = itemId,
                    resolution = resolution,
                    bucketStart = bucketStart,
                    samples = summary.samples,
                    minValue = summary.minValue,
                    avgValue = summary.avgValue,
                    maxValue = summary.maxValue,
                    lastValue = summary.lastValue
                )
            }

    private fun SeriesSnapshot.containerMetrics(containerId: String) = ContainerMetrics(
        id = containerId,
        cpuUsage = CpuUsage(
            usagePercentPerCore = 0.0,
            usagePercentTotal = value(MetricId.CONTAINER_CPU_PERCENT, containerId) ?: 0.0,
            throttlingData = ThrottlingData(0, 0, 0)
        ),
        memoryUsage = MemoryUsage(
            usageBytes = value(MetricId.CONTAINER_MEMORY_USED_BYTES, containerId)?.toLong() ?: 0L,
            usagePercent = value(MetricId.CONTAINER_MEMORY_USED_PERCENT, containerId) ?: 0.0,
            limitBytes = value(MetricId.CONTAINER_MEMORY_LIMIT_BYTES, containerId)?.toLong() ?: 0L
        ),
        currentPid = 0,
        networkUsage = NetworkUsage(
            bytesReceived = value(MetricId.CONTAINER_RX_BYTES, containerId)?.toLong() ?: 0L,
            bytesTransferred = value(MetricId.CONTAINER_TX_BYTES, containerId)?.toLong() ?: 0L
        ),
        blockIOUsage = BlockIOUsage(
            bytesWritten = value(MetricId.CONTAINER_BLOCK_WRITE_BYTES, containerId)?.toLong() ?: 0L,
            bytesRead = value(MetricId.CONTAINER_BLOCK_READ_BYTES, containerId)?.toLong() ?: 0L
        )
    )

    private fun SeriesSnapshot.upsMetrics(id: String, operatingNormally: Boolean) = UpsDevice.Metrics(
        id = id,
        batteryMetrics = UpsDevice.Metrics.BatteryMetrics(
            capacity = null,
            chargePercent = value(MetricId.UPS_BATTERY_CHARGE_PERCENT, id)?.toInt(),
            runtime = null,
            voltage = value(MetricId.UPS_BATTERY_VOLTAGE, id)?.toFloat(),
            voltageNominal = null,
            chargerStatus = null
        ),
        inputMetrics = UpsDevice.Metrics.InputMetrics(
            current = null,
            frequency = null,
            voltage = value(MetricId.UPS_INPUT_VOLTAGE, id)?.toFloat()
        ),
        outputMetrics = UpsDevice.Metrics.OutputMetrics(
            current = null,
            frequency = null,
            powerFactor = null,
            voltage = value(MetricId.UPS_OUTPUT_VOLTAGE, id)?.toFloat()
        ),
        loadPercent = value(MetricId.UPS_LOAD_PERCENT, id)?.toInt(),
        realPowerLoadWatts = value(MetricId.UPS_LOAD_WATTS, id)?.toInt(),
        powerLoadVA = value(MetricId.UPS_LOAD_VA, id)?.toInt(),
        upsStatus = if (operatingNormally) listOf(UpsDevice.Status.OnLine) else listOf(UpsDevice.Status.Unknown)
    )
}
