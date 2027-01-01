package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import com.krillsson.monitee.desktop.agent.LocalApiClient
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.time.ZonedDateTime

@Composable
fun StatusWindow(
    focusRequests: Int,
    status: AgentStatus,
    pendingAction: ServiceAction?,
    actionError: String?,
    client: LocalApiClient,
    onAction: (ServiceAction) -> Unit,
    offeredUpdate: ReleaseVersion?,
    currentVersion: ReleaseVersion?,
    updateProgress: UpdateProgress,
    onUpdate: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pairingCode by remember { mutableStateOf<PairingCode>(PairingCode.Hidden) }
    Window(
        onCloseRequest = onClose,
        title = "Monitee Agent",
        icon = remember { BitmapPainter(useResource("icon.png", ::loadImageBitmap)) },
        state = rememberWindowState(size = DpSize(420.dp, 680.dp))
    ) {
        window.minimumSize = Dimension(380, 480)
        LaunchedEffect(focusRequests) { window.toFront() }
        MoniteeTheme(dark = isSystemInDarkTheme()) {
            StatusScreen(
                status = status,
                pendingAction = pendingAction,
                actionError = actionError,
                offeredUpdate = offeredUpdate,
                currentVersion = currentVersion,
                updateProgress = updateProgress,
                pairingCode = pairingCode,
                now = ZonedDateTime.now(),
                onAction = onAction,
                onUpdate = onUpdate,
                onShowPairing = {
                    scope.launch {
                        pairingCode = withContext(Dispatchers.IO) { client.pairingUri() }
                            ?.let { PairingCode.Shown(it) }
                            ?: PairingCode.NoAddress
                    }
                },
                onHidePairing = { pairingCode = PairingCode.Hidden }
            )
        }
    }
}
