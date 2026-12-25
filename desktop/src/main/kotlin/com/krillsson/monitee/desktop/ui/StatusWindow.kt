package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import com.krillsson.monitee.desktop.agent.LocalApiClient
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.actions
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StatusWindow(
    status: AgentStatus,
    actionError: String?,
    client: LocalApiClient,
    onAction: (ServiceAction) -> Unit,
    offeredUpdate: ReleaseVersion?,
    updateProgress: UpdateProgress,
    onUpdate: () -> Unit,
    onClose: () -> Unit
) {
    Window(
        onCloseRequest = onClose,
        title = "Monitee Agent",
        icon = remember { BitmapPainter(useResource("icon.png", ::loadImageBitmap)) },
        state = rememberWindowState(size = DpSize(420.dp, 640.dp))
    ) {
        MaterialTheme {
            Surface(Modifier.fillMaxSize()) {
                Column(
                    Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusHeader(status)
                    ActionButtons(status, onAction)
                    actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    UpdateSection(offeredUpdate, updateProgress, onUpdate)
                    status.lifecycle?.let { lifecycle ->
                        Text("Version ${lifecycle.version}", style = MaterialTheme.typography.bodyMedium)
                        Text("Events", style = MaterialTheme.typography.titleSmall)
                        lifecycle.events.asReversed().forEach { event ->
                            Text("${event.timestamp}  ${event.state}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    PairingSection(client, enabled = status.lifecycle?.isRunning == true)
                }
            }
        }
    }
}

@Composable
private fun StatusHeader(status: AgentStatus) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(16.dp).background(status.display.color(), CircleShape))
        Text(status.display.label, style = MaterialTheme.typography.headlineSmall)
    }
    status.lifecycle?.let { Text("Since ${it.since}", style = MaterialTheme.typography.bodySmall) }
    status.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun ActionButtons(status: AgentStatus, onAction: (ServiceAction) -> Unit) {
    val actions = status.service.actions()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ServiceAction.entries.forEach { action ->
            Button(onClick = { onAction(action) }, enabled = action.isAllowed(actions)) { Text(action.label) }
        }
    }
}

@Composable
private fun UpdateSection(offeredUpdate: ReleaseVersion?, progress: UpdateProgress, onUpdate: () -> Unit) {
    offeredUpdate?.let { version ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Version $version is available", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onUpdate, enabled = progress != UpdateProgress.Working) { Text(updateLabel(version, progress)) }
        }
    }
    (progress as? UpdateProgress.Failed)?.let { Text(it.message, color = MaterialTheme.colorScheme.error) }
}

fun updateLabel(version: ReleaseVersion, progress: UpdateProgress): String = when (progress) {
    UpdateProgress.Working -> "Updating to $version…"
    else -> "Update to $version"
}

@Composable
private fun PairingSection(client: LocalApiClient, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf<String?>(null) }
    var missing by remember { mutableStateOf(false) }
    Text("Add this server to the app", style = MaterialTheme.typography.titleSmall)
    when (val shown = uri) {
        null -> OutlinedButton(
            enabled = enabled,
            onClick = {
                scope.launch {
                    val fetched = withContext(Dispatchers.IO) { client.pairingUri() }
                    uri = fetched
                    missing = fetched == null
                }
            }
        ) { Text("Show pairing QR code") }

        else -> {
            QrCode(shown)
            Text("The code carries the agent's username and password.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { uri = null }) { Text("Hide") }
        }
    }
    if (missing) {
        Text("The agent found no address to put in the code. Set pairing.advertise in configuration.yml.", style = MaterialTheme.typography.bodySmall)
    }
}
