package com.krillsson.monitee.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.krillsson.monitee.desktop.agent.LifecycleEvent
import com.krillsson.monitee.desktop.service.ServiceAction
import com.krillsson.monitee.desktop.service.actions
import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import java.time.ZonedDateTime
import java.time.format.FormatStyle
import java.util.Locale

sealed interface PairingCode {
    data object Hidden : PairingCode
    data class Shown(val uri: String) : PairingCode
    data object NoAddress : PairingCode
}

private const val RECENT_EVENTS = 6
private val ACTION_ORDER = listOf(ServiceAction.START, ServiceAction.RESTART, ServiceAction.STOP)
private val PanelShape = RoundedCornerShape(14.dp)
private val BADGE_INSET = 54.dp

@Composable
fun StatusScreen(
    status: AgentStatus,
    pendingAction: ServiceAction?,
    actionError: String?,
    offeredUpdate: ReleaseVersion?,
    currentVersion: ReleaseVersion?,
    updateProgress: UpdateProgress,
    pairingCode: PairingCode,
    now: ZonedDateTime,
    onAction: (ServiceAction) -> Unit,
    onUpdate: () -> Unit,
    onShowPairing: () -> Unit,
    onHidePairing: () -> Unit,
    locale: Locale = Locale.getDefault()
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusPanel(status, pendingAction, now, locale, onAction)
            actionError?.let { ErrorBanner(it) }
            offeredUpdate?.let { UpdatePanel(it, currentVersion, updateProgress, onUpdate) }
            PairingPanel(pairingCode, enabled = status.lifecycle?.isRunning == true, onShowPairing, onHidePairing)
            status.lifecycle?.events?.takeIf { it.isNotEmpty() }?.let { ActivityPanel(it, now, locale) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusPanel(
    status: AgentStatus,
    pendingAction: ServiceAction?,
    now: ZonedDateTime,
    locale: Locale,
    onAction: (ServiceAction) -> Unit
) {
    val allowed = ACTION_ORDER.filter { it.isAllowed(status.service.actions()) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusBeacon(status.display.color())
            Spacer(Modifier.width(14.dp))
            Column {
                Text(status.display.label, style = MaterialTheme.typography.headlineSmall)
                status.lifecycle?.let { lifecycle ->
                    Text(
                        "Since ${moment(lifecycle.since, now, locale)}  ·  Agent ${lifecycle.version}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        statusSummary(status)?.let { summary ->
            Spacer(Modifier.height(12.dp))
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = when (status.display) {
                    DisplayStatus.FAILED, DisplayStatus.NOT_RESPONDING -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        if (allowed.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allowed.forEach { action ->
                    ActionButton(action, pending = action == pendingAction, enabled = pendingAction == null) { onAction(action) }
                }
            }
        }
    }
}

@Composable
private fun StatusBeacon(color: Color) {
    Box(Modifier.size(44.dp).background(color.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(16.dp).background(color, CircleShape))
    }
}

@Composable
private fun ActionButton(action: ServiceAction, pending: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val content: @Composable RowScope.() -> Unit = {
        when {
            pending -> CircularProgressIndicator(Modifier.size(16.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            else -> Icon(action.icon(), contentDescription = null, Modifier.size(18.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(action.label)
    }
    val padding = ButtonDefaults.ButtonWithIconContentPadding
    when (action) {
        ServiceAction.START -> Button(onClick, enabled = enabled, contentPadding = padding, content = content)
        ServiceAction.RESTART -> FilledTonalButton(onClick, enabled = enabled, contentPadding = padding, content = content)
        ServiceAction.STOP -> OutlinedButton(onClick, enabled = enabled, contentPadding = padding, content = content)
    }
}

private fun ServiceAction.icon(): ImageVector = when (this) {
    ServiceAction.START -> MoniteeIcons.Start
    ServiceAction.STOP -> MoniteeIcons.Stop
    ServiceAction.RESTART -> MoniteeIcons.Restart
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(MoniteeIcons.Warning, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
private fun UpdatePanel(version: ReleaseVersion, currentVersion: ReleaseVersion?, progress: UpdateProgress, onUpdate: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(MoniteeIcons.Download, background = colors.primary, tint = colors.onPrimary)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Version $version is available", style = MaterialTheme.typography.titleSmall)
                    Text(
                        updateDetail(currentVersion, progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (progress is UpdateProgress.Failed) colors.error else colors.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            when (progress) {
                UpdateProgress.Working -> LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(start = BADGE_INSET).height(6.dp),
                    color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round
                )

                else -> Button(onClick = onUpdate, Modifier.padding(start = BADGE_INSET)) { Text(updateButtonLabel(progress)) }
            }
        }
    }
}

fun updateDetail(currentVersion: ReleaseVersion?, progress: UpdateProgress): String = when (progress) {
    UpdateProgress.Working -> "Downloading and installing. The agent restarts when it is done."
    is UpdateProgress.Failed -> progress.message
    UpdateProgress.Idle -> currentVersion?.let { "You have $it. Updates the agent and this app." } ?: "Updates the agent and this app."
}

fun updateButtonLabel(progress: UpdateProgress): String = when (progress) {
    is UpdateProgress.Failed -> "Try again"
    else -> "Update now"
}

fun updateLabel(version: ReleaseVersion, progress: UpdateProgress): String = when (progress) {
    UpdateProgress.Working -> "Updating to $version…"
    else -> "Update to $version"
}

@Composable
private fun PairingPanel(code: PairingCode, enabled: Boolean, onShow: () -> Unit, onHide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(MoniteeIcons.QrCode, background = colors.secondaryContainer, tint = colors.onSecondaryContainer)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Connect the Monitee app", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        code is PairingCode.Shown -> "In the app, add a server and scan this code."
                        enabled -> "Scan a QR code in the app to add this computer."
                        else -> "Available once the agent is running."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        when (code) {
            is PairingCode.Shown -> {
                Box(
                    Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).background(Color.White)
                ) {
                    QrCode(code.uri, size = 208.dp)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(MoniteeIcons.Lock, contentDescription = null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "The code contains the agent's username and password.",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    TextButton(onClick = onHide) { Text("Hide") }
                }
            }

            PairingCode.NoAddress -> {
                Text(
                    "The agent found no address to put in the code. Set pairing.advertise in configuration.yml.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onShow, enabled = enabled) { Text("Try again") }
            }

            PairingCode.Hidden -> FilledTonalButton(
                onClick = onShow,
                enabled = enabled,
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
            ) {
                Icon(MoniteeIcons.QrCode, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Show QR code")
            }
        }
    }
}

@Composable
private fun ActivityPanel(events: List<LifecycleEvent>, now: ZonedDateTime, locale: Locale) {
    val recent = events.asReversed().take(RECENT_EVENTS)
    Panel {
        Text("Recent activity", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        recent.forEachIndexed { index, event ->
            Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                TimelineMarker(lifecycleStateColor(event.state), first = index == 0, last = index == recent.lastIndex)
                Spacer(Modifier.width(12.dp))
                Text(
                    lifecycleStateLabel(event.state),
                    Modifier.weight(1f).padding(vertical = 9.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    moment(event.timestamp, now, locale, FormatStyle.MEDIUM),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TimelineMarker(color: Color, first: Boolean, last: Boolean) {
    val line = MaterialTheme.colorScheme.outline
    Box(
        Modifier.width(12.dp).fillMaxHeight().drawBehind {
            val x = size.width / 2
            val top = if (first) size.height / 2 else 0f
            val bottom = if (last) size.height / 2 else size.height
            drawLine(line, Offset(x, top), Offset(x, bottom), strokeWidth = 2.dp.toPx())
        },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(12.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .padding(2.dp)
                .background(color, CircleShape)
        )
    }
}

private fun lifecycleStateColor(state: String): Color = when (state) {
    "RUNNING" -> DisplayStatus.RUNNING.color()
    else -> DisplayStatus.STARTING.color()
}

@Composable
private fun IconBadge(icon: ImageVector, background: Color, tint: Color) {
    Box(Modifier.size(40.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = tint)
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = PanelShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}
