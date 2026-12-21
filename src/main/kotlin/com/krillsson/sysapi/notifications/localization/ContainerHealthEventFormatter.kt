package com.krillsson.sysapi.notifications.localization

import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.domain.docker.displayName
import com.krillsson.sysapi.docker.ContainerService
import org.springframework.stereotype.Component

@Component
class ContainerHealthEventFormatter(
    private val containerService: ContainerService,
) {
    companion object {
        private const val MAX_OUTPUT_LENGTH = 200
        private val whitespace = Regex("\\s+")
    }

    fun formatOngoingDescription(monitoredItemId: String?): String {
        val container = container(monitoredItemId)
        val output = container?.lastHealthCheckOutput()
        return when (output) {
            null -> "Container ${displayName(container, monitoredItemId)} is unhealthy"
            else -> "Container ${displayName(container, monitoredItemId)} is unhealthy: $output"
        }
    }

    fun formatResolvedDescription(monitoredItemId: String?, formattedDuration: String): String =
        "Container ${displayName(container(monitoredItemId), monitoredItemId)} is healthy again after $formattedDuration"

    private fun container(monitoredItemId: String?): Container? =
        monitoredItemId?.let { containerService.container(it) }

    private fun displayName(container: Container?, monitoredItemId: String?): String =
        container?.displayName() ?: monitoredItemId.orEmpty().take(12)

    private fun Container.lastHealthCheckOutput(): String? =
        health?.logEntries?.lastOrNull()?.output
            ?.replace(whitespace, " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { if (it.length > MAX_OUTPUT_LENGTH) it.take(MAX_OUTPUT_LENGTH - 1) + "…" else it }
}
