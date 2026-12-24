package com.krillsson.sysapi.core.history.series

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.Optional
import java.util.UUID

interface MetricSeriesKey {
    val metric: MetricId
    val itemId: String
}

@Repository
@Transactional(readOnly = true)
interface MetricSeriesBucketRepository : JpaRepository<MetricSeriesBucketEntity, UUID> {

    @Query("select distinct b.metric as metric, b.itemId as itemId from MetricSeriesBucketEntity b where b.resolution = :resolution")
    fun findDistinctSeries(@Param("resolution") resolution: MetricResolution): List<MetricSeriesKey>

    fun findByMetricAndItemIdAndResolutionAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
        metric: MetricId,
        itemId: String,
        resolution: MetricResolution,
        from: Instant,
        to: Instant
    ): List<MetricSeriesBucketEntity>

    fun findByMetricAndItemIdAndResolutionAndBucketStartIn(
        metric: MetricId,
        itemId: String,
        resolution: MetricResolution,
        bucketStarts: Collection<Instant>
    ): List<MetricSeriesBucketEntity>

    fun findFirstByResolutionOrderByBucketStartAsc(resolution: MetricResolution): Optional<MetricSeriesBucketEntity>

    fun findFirstByResolutionOrderByBucketStartDesc(resolution: MetricResolution): Optional<MetricSeriesBucketEntity>

    fun findByResolutionAndMetricInAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
        resolution: MetricResolution,
        metrics: Collection<MetricId>,
        from: Instant,
        to: Instant
    ): List<MetricSeriesBucketEntity>

    fun findByResolutionAndItemIdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
        resolution: MetricResolution,
        itemId: String,
        from: Instant,
        to: Instant
    ): List<MetricSeriesBucketEntity>

    fun findFirstByMetricAndItemIdAndResolutionOrderByBucketStartDesc(
        metric: MetricId,
        itemId: String,
        resolution: MetricResolution
    ): Optional<MetricSeriesBucketEntity>

    fun findFirstByMetricAndItemIdAndResolutionOrderByBucketStartAsc(
        metric: MetricId,
        itemId: String,
        resolution: MetricResolution
    ): Optional<MetricSeriesBucketEntity>

    @Modifying
    @Transactional
    @Query("update MetricSeriesBucketEntity b set b.itemId = :to where b.resolution in :resolutions and b.metric in :metrics and b.itemId = :from")
    fun moveItem(
        @Param("resolutions") resolutions: Collection<MetricResolution>,
        @Param("metrics") metrics: Collection<MetricId>,
        @Param("from") from: String,
        @Param("to") to: String
    ): Int

    @Modifying
    @Transactional
    @Query("delete from MetricSeriesBucketEntity b where b.resolution = :resolution and b.bucketStart < :before")
    fun deleteOlderThan(
        @Param("resolution") resolution: MetricResolution,
        @Param("before") before: Instant
    ): Int
}
