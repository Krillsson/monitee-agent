package com.krillsson.monitee.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.application
import com.krillsson.monitee.desktop.agent.LocalApiClient
import com.krillsson.monitee.desktop.service.ProcessCommandRunner
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.ServiceController
import com.krillsson.monitee.desktop.status.StatusPoller
import com.krillsson.monitee.desktop.ui.AgentTray
import com.krillsson.monitee.desktop.ui.StatusWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration

private val POLL_WHILE_OPEN = Duration.ofSeconds(2)
private val POLL_IN_TRAY = Duration.ofSeconds(10)

fun main() {
    val runner = ProcessCommandRunner()
    val controller = ServiceController.forCurrentOs(runner)
    val client = LocalApiClient()
    val poller = StatusPoller(controller, client)
    val trayAvailable = TrayAvailability.check(runner, System.getProperty("os.name"))

    application {
        var windowOpen by remember { mutableStateOf(!trayAvailable) }
        var actionError by remember { mutableStateOf<String?>(null) }
        val status by poller.status.collectAsState()
        val scope = rememberCoroutineScope()

        LaunchedEffect(Unit) {
            poller.run { if (windowOpen) POLL_WHILE_OPEN else POLL_IN_TRAY }
        }

        val perform: (ServiceAction) -> Unit = { action ->
            scope.launch {
                actionError = withContext(Dispatchers.IO) { action.perform(controller) }
                poller.refreshNow()
            }
        }

        if (trayAvailable) {
            AgentTray(status, onOpen = { windowOpen = true; poller.refreshNow() }, onAction = perform, onQuit = ::exitApplication)
        }
        if (windowOpen) {
            StatusWindow(
                status = status,
                actionError = actionError,
                client = client,
                onAction = perform,
                onClose = { if (trayAvailable) windowOpen = false else exitApplication() }
            )
        }
    }
}
