package com.krillsson.sysapi.bash

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.MappingIterator
import com.fasterxml.jackson.databind.ObjectMapper
import com.krillsson.monitee.process.CommandLookup
import com.krillsson.monitee.process.CommandResult
import com.krillsson.monitee.process.CommandRunner
import com.krillsson.monitee.process.LineStream
import com.krillsson.sysapi.config.JournalLogsConfiguration
import com.krillsson.sysapi.systemd.SystemDaemonJournalEntry
import com.krillsson.sysapi.util.logger
import com.krillsson.sysapi.util.toOffsetDateTime
import reactor.core.publisher.Flux
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class JournalCtl(
    private val mapper: ObjectMapper,
    private val journalLogsConfiguration: JournalLogsConfiguration,
    private val runner: CommandRunner
) {
    companion object {
        private val JOURNALD_TIME_FORMAT_PATTERN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        val probeCommand = listOf("journalctl", "--output=json", "-n", "1")

        fun entriesCommand(serviceUnitName: String) = listOf("journalctl", "--output=json", "--unit=$serviceUnitName")

        fun tailCommand(serviceUnitName: String) = entriesCommand(serviceUnitName) + listOf("-n", "0", "--follow")

        fun linesCommand(
            serviceUnitName: String,
            limit: Int?,
            since: Instant?,
            until: Instant?
        ): List<String> = entriesCommand(serviceUnitName) + when {
            limit != null && limit >= 0 -> listOf("-n", limit.toString())
            else -> timeFilter("--since", since) + timeFilter("--until", until)
        }

        fun unreadableReason(probe: CommandResult): String? = when {
            probe.stderr.contains("unsupported feature") -> "The journal was written by a newer systemd than this journalctl can read"
            probe.stderr.contains("insufficient permissions") -> "Not allowed to read the journal. Add the agent's user to the systemd-journal group"
            probe.stdout.isBlank() -> "The journal is empty. In Docker, mount /var/log/journal, /run/log/journal and /etc/machine-id"
            else -> null
        }

        private fun timeFilter(option: String, instant: Instant?) = when (instant) {
            null -> emptyList()
            else -> listOf(option, JOURNALD_TIME_FORMAT_PATTERN.format(instant.toOffsetDateTime()))
        }
    }

    private val logger by logger()

    class JournalForServiceOutput : ArrayList<JournalForServiceOutput.Line>() {
        @JsonIgnoreProperties(ignoreUnknown = true)
        data class Line(
            @JsonProperty("MESSAGE")
            val message: String,
            @JsonProperty("__REALTIME_TIMESTAMP")
            val timestamp: Long
        )
    }

    fun supportedBySystem(): Boolean {
        return CommandLookup.isOnPath("journalctl")
    }

    fun unreadableReason(): String? {
        return unreadableReason(runner.run(probeCommand))
    }

    fun tailLines(
        serviceUnitName: String
    ): Flux<SystemDaemonJournalEntry> {
        return if (journalLogsConfiguration.enabled && CommandArgument.isUnitName(serviceUnitName)) {
            follow(tailCommand(serviceUnitName))
                .map { it.convertJsonStringToEntries() }
                .flatMapIterable { it }
        } else {
            Flux.empty<SystemDaemonJournalEntry>()
        }
    }

    fun lines(
        serviceUnitName: String,
        limit: Int? = null,
        since: Instant? = null,
        until: Instant? = null
    ): List<SystemDaemonJournalEntry> {
        return if (journalLogsConfiguration.enabled && CommandArgument.isUnitName(serviceUnitName)) {
            runner.run(linesCommand(serviceUnitName, limit, since, until)).stdout.convertJsonStringToEntries()
        } else {
            emptyList()
        }
    }

    fun firstLine(
        serviceUnitName: String
    ): SystemDaemonJournalEntry? {
        return if (journalLogsConfiguration.enabled && CommandArgument.isUnitName(serviceUnitName)) {
            runner.run(entriesCommand(serviceUnitName)).stdout.convertJsonStringToEntries().firstOrNull()
        } else {
            null
        }
    }

    private fun follow(command: List<String>): Flux<String> = Flux.create { emitter ->
        try {
            val stream = LineStream(command)
            emitter.onDispose(stream::close)
            thread(isDaemon = true, name = "journalctl-follow") {
                try {
                    val exitCode = stream.forEachLine(emitter::next)
                    when (exitCode) {
                        0 -> emitter.complete()
                        else -> emitter.error(IllegalStateException("Command exited with code $exitCode"))
                    }
                } catch (exception: IOException) {
                    emitter.error(exception)
                }
            }
        } catch (exception: IOException) {
            emitter.error(exception)
        }
    }

    private fun String.convertJsonStringToEntries(): List<SystemDaemonJournalEntry> {
        return when {
            isBlank() -> emptyList()
            else -> parseEntries()
        }
    }

    private fun String.parseEntries(): List<SystemDaemonJournalEntry> {
        return try {
            val messages = mutableListOf<SystemDaemonJournalEntry>()
            val iterator: MappingIterator<JournalForServiceOutput.Line> =
                mapper.readerFor(JournalForServiceOutput.Line::class.java).readValues(this)
            val lines = iterator.readAll()
            lines.forEach {
                val instant = Instant.ofEpochSecond(TimeUnit.MICROSECONDS.toSeconds(it.timestamp))
                messages += SystemDaemonJournalEntry(instant, it.message)
            }
            return messages
        } catch (e: Exception) {
            logger.error("Unable to parse json", e)
            emptyList()
        }
    }
}