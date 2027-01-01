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
import com.krillsson.monitee.desktop.service.AppFirstLaunch
import com.krillsson.monitee.desktop.service.AppServiceController
import com.krillsson.monitee.desktop.service.LaunchdServiceController
import com.krillsson.monitee.desktop.service.OutdatedAgent
import com.krillsson.monitee.desktop.service.PreferencesFirstLaunchStore
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.ServiceController
import com.krillsson.monitee.desktop.status.StatusPoller
import com.krillsson.monitee.desktop.ui.AgentTray
import com.krillsson.monitee.desktop.ui.StatusWindow
import com.krillsson.monitee.desktop.update.Browser
import com.krillsson.monitee.desktop.update.DesktopUpdateNotifications
import com.krillsson.monitee.desktop.update.DetachedProcessStarter
import com.krillsson.monitee.desktop.update.GithubReleases
import com.krillsson.monitee.desktop.update.Installation
import com.krillsson.monitee.desktop.update.PreferencesNotifiedVersionStore
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateNotifier
import com.krillsson.monitee.desktop.update.UpdateOutcome
import com.krillsson.monitee.desktop.update.UpdateProgress
import com.krillsson.monitee.desktop.update.Updater
import com.krillsson.monitee.desktop.update.offeredUpdate
import com.krillsson.monitee.process.ProcessCommandRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration

private val POLL_WHILE_OPEN = Duration.ofSeconds(2)
private val POLL_IN_TRAY = Duration.ofSeconds(10)
private const val INSTALL_TIMEOUT_SECONDS = 30L * 60

fun main(args: Array<String>) {
    System.setProperty("apple.awt.application.appearance", "system")
    val openRequests = MutableStateFlow(0)
    if (Launch.isOnlyInstance(System.getProperty("os.name")) { openRequests.update { it + 1 } }) {
        runApp(args.toList(), openRequests)
    }
}

private fun runApp(args: List<String>, openRequests: StateFlow<Int>) {
    val runner = ProcessCommandRunner()
    val appPath: String? = System.getProperty("jpackage.app-path")
    val zipServiceInstalled = File(LaunchdServiceController.PLIST).exists()
    AppServiceController.helper(appPath)?.let { helper ->
        AppFirstLaunch(PreferencesFirstLaunchStore(), runner, helper, zipServiceInstalled).run()
    }
    val controller = ServiceController.forCurrentOs(runner, appPath, zipServiceInstalled)
    val client = LocalApiClient()
    val poller = StatusPoller(controller, client)
    val osName = System.getProperty("os.name")
    val trayAvailable = TrayAvailability.check(runner, osName)
    val starter = DetachedProcessStarter()
    val updater = Updater(
        installation = Installation.detect(osName, System.getProperty("os.arch"), appPath, runner),
        releases = GithubReleases(),
        runner = ProcessCommandRunner(INSTALL_TIMEOUT_SECONDS),
        starter = starter,
        browser = Browser(osName)
    )
    val currentVersion = ReleaseVersion.ofThisApp()
    val outdatedAgent = OutdatedAgent(controller, currentVersion)

    application {
        var windowOpen by remember { mutableStateOf(Launch.opensWindow(args, osName, trayAvailable)) }
        var focusRequests by remember { mutableStateOf(0) }
        val openRequested by openRequests.collectAsState()
        var actionError by remember { mutableStateOf<String?>(null) }
        var pendingAction by remember { mutableStateOf<ServiceAction?>(null) }
        var updateProgress by remember { mutableStateOf<UpdateProgress>(UpdateProgress.Idle) }
        val status by poller.status.collectAsState()
        val scope = rememberCoroutineScope()
        val update = offeredUpdate(status.lifecycle?.availableUpdate, currentVersion)

        LaunchedEffect(Unit) {
            poller.run { if (windowOpen) POLL_WHILE_OPEN else POLL_IN_TRAY }
        }

        val perform: (ServiceAction) -> Unit = { action ->
            if (pendingAction == null) {
                pendingAction = action
                scope.launch {
                    actionError = withContext(Dispatchers.IO) { action.perform(controller) }
                    pendingAction = null
                    poller.refreshNow()
                }
            }
        }

        LaunchedEffect(status) {
            if (outdatedAgent.needsRestart(status)) {
                perform(ServiceAction.RESTART)
            }
        }

        val install: (ReleaseVersion) -> Unit = { version ->
            if (updateProgress != UpdateProgress.Working) {
                updateProgress = UpdateProgress.Working
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) { updater.update(version) }
                    updateProgress = when (outcome) {
                        is UpdateOutcome.Failed -> UpdateProgress.Failed(outcome.message)
                        else -> UpdateProgress.Idle
                    }
                    if (outcome == UpdateOutcome.Installed) {
                        Launch.handOverToNextInstance()
                        appPath?.let { starter.start(listOf(it)) }
                        exitApplication()
                    }
                }
            }
        }

        val openWindow: () -> Unit = { windowOpen = true; focusRequests++; poller.refreshNow() }
        LaunchedEffect(openRequested) {
            if (openRequested > 0) {
                openWindow()
            }
        }
        val notifier = remember {
            UpdateNotifier(
                PreferencesNotifiedVersionStore(),
                DesktopUpdateNotifications(
                    onOpen = { scope.launch { openWindow() } },
                    onUpdate = { version -> scope.launch { install(version) } }
                )
            )
        }

        LaunchedEffect(update) {
            withContext(Dispatchers.IO) { notifier.onOffered(update) }
        }

        if (trayAvailable) {
            AgentTray(
                status,
                monochrome = osName.lowercase().startsWith("mac"),
                onOpen = openWindow,
                onAction = perform,
                offeredUpdate = update,
                updateProgress = updateProgress,
                onUpdate = { update?.let(install) },
                onQuit = ::exitApplication
            )
        }
        if (windowOpen) {
            StatusWindow(
                focusRequests = focusRequests,
                status = status,
                pendingAction = pendingAction,
                actionError = actionError,
                client = client,
                onAction = perform,
                offeredUpdate = update,
                currentVersion = currentVersion,
                updateProgress = updateProgress,
                onUpdate = { update?.let(install) },
                onClose = { if (trayAvailable) windowOpen = false else exitApplication() }
            )
        }
    }
}
