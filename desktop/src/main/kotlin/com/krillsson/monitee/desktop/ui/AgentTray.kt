package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.actions
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import dev.nucleusframework.tray.Tray
import dev.nucleusframework.tray.utils.isMenuBarInDarkMode

@Composable
fun AgentTray(
    status: AgentStatus,
    monochrome: Boolean,
    onOpen: () -> Unit,
    onAction: (ServiceAction) -> Unit,
    offeredUpdate: ReleaseVersion?,
    updateProgress: UpdateProgress,
    onUpdate: () -> Unit,
    onQuit: () -> Unit
) {
    val actions = status.service.actions()
    val ink = trayInk(isMenuBarInDarkMode())
    Tray(
        iconContent = { TrayGlyph(ink, status.display.trayBadge(ink, monochrome), updateAvailable = offeredUpdate != null, modifier = Modifier.fillMaxSize()) },
        tooltip = trayTooltip(status, offeredUpdate),
        primaryAction = onOpen
    ) {
        Item(label = "Agent: ${status.display.label}", isEnabled = false)
        Divider()
        if (offeredUpdate != null) {
            Item(label = updateLabel(offeredUpdate, updateProgress), isEnabled = updateProgress != UpdateProgress.Working) { onUpdate() }
            Divider()
        }
        ServiceAction.entries.forEach { action ->
            Item(label = action.label, isEnabled = action.isAllowed(actions)) { onAction(action) }
        }
        Divider()
        Item(label = "Open Monitee Agent") { onOpen() }
        Item(label = "Quit") { onQuit() }
    }
}

fun trayTooltip(status: AgentStatus, offeredUpdate: ReleaseVersion?): String = when (offeredUpdate) {
    null -> "Monitee agent: ${status.display.label}"
    else -> "Monitee agent: ${status.display.label}, update to $offeredUpdate available"
}
