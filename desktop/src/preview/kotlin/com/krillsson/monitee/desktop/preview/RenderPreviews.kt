package com.krillsson.monitee.desktop.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.krillsson.monitee.desktop.agent.AgentLifecycle
import com.krillsson.monitee.desktop.agent.LifecycleEvent
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.ServiceState
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import com.krillsson.monitee.desktop.ui.MoniteeTheme
import com.krillsson.monitee.desktop.ui.PairingCode
import com.krillsson.monitee.desktop.ui.StatusScreen
import com.krillsson.monitee.desktop.ui.TrayGlyph
import com.krillsson.monitee.desktop.ui.trayBadge
import com.krillsson.monitee.desktop.ui.trayInk
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.time.ZonedDateTime
import java.util.Locale

private const val SCALE = 2f
private const val WINDOW_WIDTH = 420
private const val WINDOW_HEIGHT = 680
private val NOW = ZonedDateTime.parse("2026-12-27T14:30:00+01:00[Europe/Stockholm]")
private val CURRENT = ReleaseVersion(0, 52, 0)
private val NEXT = ReleaseVersion(0, 53, 0)

private data class WindowPreview(
    val name: String,
    val status: AgentStatus,
    val pendingAction: ServiceAction? = null,
    val actionError: String? = null,
    val offeredUpdate: ReleaseVersion? = null,
    val updateProgress: UpdateProgress = UpdateProgress.Idle,
    val pairingCode: PairingCode = PairingCode.Hidden
)

private val running = AgentStatus(
    DisplayStatus.RUNNING,
    ServiceState.Running(),
    AgentLifecycle(
        version = CURRENT.toString(),
        serverId = "c0ffee",
        state = "RUNNING",
        since = "2026-12-27T08:12:41Z",
        events = listOf(
            LifecycleEvent("2026-12-26T21:03:10Z", "STARTING"),
            LifecycleEvent("2026-12-26T21:03:19Z", "RUNNING"),
            LifecycleEvent("2026-12-27T08:12:30Z", "STOPPING"),
            LifecycleEvent("2026-12-27T08:12:33Z", "STARTING"),
            LifecycleEvent("2026-12-27T08:12:41Z", "RUNNING")
        )
    ),
    null
)

private val previews = listOf(
    WindowPreview("running", running),
    WindowPreview("running-update", running, offeredUpdate = NEXT),
    WindowPreview("updating", running, offeredUpdate = NEXT, updateProgress = UpdateProgress.Working),
    WindowPreview("update-failed", running, offeredUpdate = NEXT, updateProgress = UpdateProgress.Failed("The download failed or did not match the release")),
    WindowPreview("pairing", running, pairingCode = PairingCode.Shown("monitee://pair?url=https%3A%2F%2F192.168.1.20%3A8443&user=admin&password=correct-horse")),
    WindowPreview("pairing-no-address", running, pairingCode = PairingCode.NoAddress),
    WindowPreview("restarting", running, pendingAction = ServiceAction.RESTART),
    WindowPreview("stopped", AgentStatus(DisplayStatus.STOPPED, ServiceState.Stopped, null, null)),
    WindowPreview("stop-failed", running, actionError = "Stop failed: Interactive authentication required."),
    WindowPreview("starting", AgentStatus(DisplayStatus.STARTING, ServiceState.Starting, null, null)),
    WindowPreview("failed", AgentStatus(DisplayStatus.FAILED, ServiceState.Failing("The service exited with code 1"), null, "The service exited with code 1")),
    WindowPreview("not-responding", AgentStatus(DisplayStatus.NOT_RESPONDING, ServiceState.Running(), null, null)),
    WindowPreview("not-installed", AgentStatus(DisplayStatus.NOT_INSTALLED, ServiceState.NotInstalled, null, null))
)

fun main(args: Array<String>) {
    val output = File(args.single()).apply { mkdirs() }
    listOf(false, true).forEach { dark ->
        val theme = if (dark) "dark" else "light"
        previews.forEach { preview ->
            render(File(output, "window-${preview.name}-$theme.png"), WINDOW_WIDTH, WINDOW_HEIGHT) {
                MoniteeTheme(dark) { WindowContent(preview) }
            }
        }
        render(File(output, "tray-$theme.png"), 360, 44) { TrayStrip(dark, monochrome = false) }
        render(File(output, "tray-macos-$theme.png"), 360, 44) { TrayStrip(dark, monochrome = true) }
    }
    println("Rendered previews to ${output.absolutePath}")
}

@Composable
private fun WindowContent(preview: WindowPreview) {
    StatusScreen(
        status = preview.status,
        pendingAction = preview.pendingAction,
        actionError = preview.actionError,
        offeredUpdate = preview.offeredUpdate,
        currentVersion = CURRENT,
        updateProgress = preview.updateProgress,
        pairingCode = preview.pairingCode,
        now = NOW,
        onAction = {},
        onUpdate = {},
        onShowPairing = {},
        onHidePairing = {},
        locale = Locale.UK
    )
}

@Composable
private fun TrayStrip(dark: Boolean, monochrome: Boolean) {
    val background = if (dark) Color(0xFF2B2B2B) else Color(0xFFECECEC)
    Row(
        Modifier.fillMaxSize().background(background).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(DisplayStatus.RUNNING, DisplayStatus.STARTING, DisplayStatus.FAILED, DisplayStatus.STOPPED).forEach { status ->
            listOf(false, true).forEach { update ->
                Box(Modifier.size(22.dp)) {
                    TrayGlyph(trayInk(dark), status.trayBadge(trayInk(dark), monochrome), updateAvailable = update, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

private fun render(file: File, width: Int, height: Int, content: @Composable () -> Unit) {
    ImageComposeScene((width * SCALE).toInt(), (height * SCALE).toInt(), Density(SCALE), content = content).use { scene ->
        scene.render()
        scene.render(nanoTime = 1_000_000_000L)
            .encodeToData(EncodedImageFormat.PNG)
            ?.bytes
            ?.let(file::writeBytes)
    }
}
