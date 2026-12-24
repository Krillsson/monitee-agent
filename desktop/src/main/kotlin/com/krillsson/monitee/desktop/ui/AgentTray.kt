package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.actions
import com.krillsson.monitee.desktop.status.AgentStatus
import dev.nucleusframework.tray.Tray

@Composable
fun AgentTray(
    status: AgentStatus,
    onOpen: () -> Unit,
    onAction: (ServiceAction) -> Unit,
    onQuit: () -> Unit
) {
    val actions = status.service.actions()
    Tray(
        iconContent = { Box(Modifier.size(24.dp).background(status.display.color(), CircleShape)) },
        tooltip = "Monitee agent: ${status.display.label}",
        primaryAction = onOpen
    ) {
        Item(label = "Agent: ${status.display.label}", isEnabled = false)
        Divider()
        ServiceAction.entries.forEach { action ->
            Item(label = action.label, isEnabled = action.isAllowed(actions)) { onAction(action) }
        }
        Divider()
        Item(label = "Open Monitee Agent") { onOpen() }
        Item(label = "Quit") { onQuit() }
    }
}
