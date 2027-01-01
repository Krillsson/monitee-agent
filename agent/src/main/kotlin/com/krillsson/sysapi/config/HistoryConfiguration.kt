package com.krillsson.sysapi.config

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.temporal.ChronoUnit

data class HistoryConfiguration(
        @JsonProperty val purging: HistoryPurgingConfiguration = HistoryPurgingConfiguration(7, ChronoUnit.DAYS),
        @JsonProperty val checks: CheckHistoryConfiguration = CheckHistoryConfiguration(),
        @JsonProperty val series: MetricSeriesConfiguration = MetricSeriesConfiguration()
)
