package com.krillsson.sysapi.core.history.compat

import com.krillsson.sysapi.core.history.series.MetricHistoryService
import com.krillsson.sysapi.core.history.series.MetricId
import com.krillsson.sysapi.core.history.series.MetricResolution
import com.krillsson.sysapi.core.history.series.MetricSeriesBucketEntity
import com.krillsson.sysapi.core.history.series.MetricSeriesBucketRepository
import com.krillsson.sysapi.core.history.series.MetricSeriesBuckets
import com.krillsson.sysapi.core.history.series.configWithSeriesRetention
import com.krillsson.sysapi.core.history.series.rawBucket
import com.krillsson.sysapi.core.history.series.seriesBucket
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant

class LegacyHistoryCompatServiceTest {

    private val seriesRepository = mockk<MetricSeriesBucketRepository>()
    private val stored = mutableListOf<MetricSeriesBucketEntity>()

    private val service = LegacyHistoryCompatService(
        seriesRepository,
        MetricHistoryService(seriesRepository, configWithSeriesRetention())
    )

    private val hourStart = MetricSeriesBuckets.startOf(Instant.now(), MetricResolution.HOURLY)

    @BeforeEach
    fun setUp() {
        every {
            seriesRepository.findByResolutionAndMetricInAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                any(), any(), any(), any()
            )
        } answers {
            val metrics = arg<Collection<MetricId>>(1)
            stored.within(arg(0), arg(2), arg(3)).filter { it.metric in metrics }
        }
        every {
            seriesRepository.findByResolutionAndItemIdAndBucketStartGreaterThanEqualAndBucketStartLessThanOrderByBucketStartAsc(
                any(), any(), any(), any()
            )
        } answers {
            val itemId = arg<String>(1)
            stored.within(arg(0), arg(2), arg(3)).filter { it.itemId == itemId }
        }
    }

    private fun List<MetricSeriesBucketEntity>.within(resolution: MetricResolution, from: Instant, to: Instant) =
        filter { it.resolution == resolution && !it.bucketStart.isBefore(from) && it.bucketStart.isBefore(to) }
            .sortedBy { it.bucketStart }

    private fun givenSeries(vararg buckets: MetricSeriesBucketEntity) {
        stored += buckets
    }

    @Test
    fun `merges the fast and slow raw samples of five minutes into one entry`() {
        // Given
        val fiveMinutes = hourStart.minus(Duration.ofMinutes(55))
        givenSeries(
            rawBucket(fiveMinutes.plusSeconds(10), 40.0, metric = MetricId.CPU_USAGE_PERCENT),
            rawBucket(fiveMinutes.plusSeconds(70), 60.0, metric = MetricId.CPU_USAGE_PERCENT),
            rawBucket(fiveMinutes.plusSeconds(100), 500.0, metric = MetricId.FILESYSTEM_FREE_BYTES, itemId = "fs")
        )

        // When
        val points = service.systemHistory(hourStart.minus(Duration.ofHours(1)), hourStart)

        // Then
        points shouldHaveSize 1
        points.single().timestamp shouldBe fiveMinutes
        points.single().processorMetrics.usagePercentage shouldBe 50.0
        points.single().fileSystemMetrics.single().freeSpaceBytes shouldBe 500L
    }

    @Test
    fun `fills the part of the range the tier has not rolled up yet from the finer tiers`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(4))
        val rolledUp = MetricSeriesBuckets.startOf(from, MetricResolution.HOURLY).plus(Duration.ofHours(1))
        val previousHour = hourStart.minus(Duration.ofHours(1))
        givenSeries(
            seriesBucket(MetricResolution.HOURLY, rolledUp),
            seriesBucket(MetricResolution.FIVE_MINUTE, previousHour.plus(Duration.ofMinutes(5))),
            rawBucket(hourStart.plusSeconds(30), 10.0)
        )

        // When
        val points = service.systemHistory(from, hourStart.plus(Duration.ofHours(2)))

        // Then
        points.map { it.timestamp } shouldBe listOf(rolledUp, previousHour, hourStart)
    }

    @Test
    fun `prefers the coarser tier and only fills what it leaves uncovered`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(4))
        val rolledUp = MetricSeriesBuckets.startOf(from, MetricResolution.HOURLY).plus(Duration.ofHours(1))
        val nextHour = rolledUp.plus(Duration.ofHours(1))
        givenSeries(
            seriesBucket(MetricResolution.HOURLY, rolledUp),
            seriesBucket(MetricResolution.FIVE_MINUTE, rolledUp.plus(Duration.ofMinutes(5))),
            seriesBucket(MetricResolution.FIVE_MINUTE, nextHour.plus(Duration.ofMinutes(5)))
        )

        // When
        val points = service.systemHistory(from, hourStart)

        // Then
        points.map { it.timestamp } shouldBe listOf(rolledUp, nextHour)
    }

    @Test
    fun `serves a range of months from daily buckets`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(60))
        val day = MetricSeriesBuckets.startOf(from, MetricResolution.DAILY).plus(Duration.ofDays(1))
        givenSeries(
            seriesBucket(MetricResolution.DAILY, day),
            seriesBucket(MetricResolution.HOURLY, day.plus(Duration.ofHours(3)))
        )

        // When
        val points = service.systemHistory(from, hourStart)

        // Then
        points.map { it.timestamp } shouldBe listOf(day)
    }

    @Test
    fun `treats a bucket without the running flag as a container gap`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(4))
        val running = MetricSeriesBuckets.startOf(from, MetricResolution.HOURLY).plus(Duration.ofHours(1))
        givenSeries(
            seriesBucket(MetricResolution.HOURLY, running, metric = MetricId.CONTAINER_RUNNING, itemId = "abc"),
            seriesBucket(
                MetricResolution.HOURLY,
                running.plus(Duration.ofHours(1)),
                metric = MetricId.CONTAINER_CPU_PERCENT,
                itemId = "abc"
            )
        )

        // When
        val entries = service.containerHistory("abc", from, hourStart)

        // Then
        entries shouldHaveSize 1
        entries.single().timestamp shouldBe running
    }

    @Test
    fun `reports a ups as operating normally only when the flag held`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(4))
        val normal = MetricSeriesBuckets.startOf(from, MetricResolution.HOURLY).plus(Duration.ofHours(1))
        givenSeries(
            seriesBucket(
                MetricResolution.HOURLY,
                normal,
                minValue = 1.0,
                metric = MetricId.UPS_OPERATING_NORMALLY,
                itemId = "ups-1"
            ),
            seriesBucket(
                MetricResolution.HOURLY,
                normal.plus(Duration.ofHours(1)),
                minValue = 0.0,
                metric = MetricId.UPS_OPERATING_NORMALLY,
                itemId = "ups-1"
            )
        )

        // When
        val entries = service.upsHistory("ups-1", from, hourStart)

        // Then
        entries shouldHaveSize 2
        entries.first().metrics.isOperatingNormally() shouldBe true
        entries.last().metrics.isOperatingNormally() shouldBe false
    }

    @Test
    fun `skips a ups bucket that never said whether it was operating normally`() {
        // Given
        val from = hourStart.minus(Duration.ofDays(4))
        val bucket = MetricSeriesBuckets.startOf(from, MetricResolution.HOURLY).plus(Duration.ofHours(1))
        givenSeries(seriesBucket(MetricResolution.HOURLY, bucket, metric = MetricId.UPS_LOAD_PERCENT, itemId = "ups-1"))

        // When
        val entries = service.upsHistory("ups-1", from, hourStart)

        // Then
        entries.shouldBeEmpty()
    }

    @Test
    fun `returns nothing for an inverted range`() {
        // Given
        val now = Instant.now()
        givenSeries(rawBucket(now.minus(Duration.ofMinutes(30)), 1.0))

        // When
        val points = service.systemHistory(now, now.minus(Duration.ofHours(1)))

        // Then
        points.shouldBeEmpty()
    }
}
