package com.krillsson.sysapi.core.history

import io.kotest.matchers.collections.shouldBeEmpty
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.sql.DriverManager

class WideHistoryTablesMigrationTest {

    @TempDir
    lateinit var directory: Path

    private val url by lazy { "jdbc:sqlite:${directory.resolve("database.sqlite")}" }

    private val wideTables = listOf(
        "HistorySystemLoadEntity",
        "CpuLoad",
        "CpuLoad_temperatures",
        "CoreLoad",
        "MemoryLoad",
        "Connectivity",
        "NetworkInterfaceLoad",
        "DiskLoad",
        "FileSystemLoad",
        "GpuLoad",
        "HealthData",
        "ContainerStatisticsEntity",
        "UpsMetricsHistoryEntity"
    )

    private fun migrate(target: String? = null) {
        Flyway.configure()
            .dataSource(url, null, null)
            .locations("classpath:db/migration")
            .apply { target?.let { target(it) } }
            .load()
            .migrate()
    }

    private fun execute(sql: String) {
        DriverManager.getConnection(url).use { it.createStatement().executeUpdate(sql) }
    }

    private fun tables(): List<String> = DriverManager.getConnection(url).use { connection ->
        connection.createStatement().executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'").use { rows ->
            generateSequence { if (rows.next()) rows.getString(1) else null }.toList()
        }
    }

    @Test
    fun `drops every wide history table, rows and all`() {
        // Given
        migrate(target = "22")
        execute("INSERT INTO HistorySystemLoadEntity (id, date, uptime, systemLoadAverage) VALUES ('row', 1000, 1, 1.0)")
        execute("INSERT INTO UpsMetricsHistoryEntity (id, upsId, timestamp) VALUES ('row', 'ups', 1000)")

        // When
        migrate()

        // Then
        tables().filter { it in wideTables }.shouldBeEmpty()
    }
}
