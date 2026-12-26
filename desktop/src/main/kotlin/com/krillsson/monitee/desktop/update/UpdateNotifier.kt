package com.krillsson.monitee.desktop.update

import dev.nucleusframework.notification.common.NotificationManager
import dev.nucleusframework.notification.common.NotificationResult
import dev.nucleusframework.notification.common.notification
import java.util.prefs.Preferences

interface NotifiedVersionStore {
    fun read(): ReleaseVersion?
    fun write(version: ReleaseVersion)
}

fun interface UpdateNotifications {
    fun show(version: ReleaseVersion): Boolean
}

class UpdateNotifier(private val store: NotifiedVersionStore, private val notifications: UpdateNotifications) {

    fun onOffered(version: ReleaseVersion?) {
        val notified = store.read()
        if (version != null && (notified == null || version > notified) && notifications.show(version)) {
            store.write(version)
        }
    }
}

class PreferencesNotifiedVersionStore(
    private val preferences: Preferences = Preferences.userRoot().node("com/krillsson/monitee/desktop")
) : NotifiedVersionStore {

    override fun read(): ReleaseVersion? = preferences.get(KEY, null)?.let(ReleaseVersion::parse)

    override fun write(version: ReleaseVersion) {
        preferences.put(KEY, version.toString())
        preferences.flush()
    }

    private companion object {
        const val KEY = "notifiedUpdate"
    }
}

class DesktopUpdateNotifications(
    private val onOpen: () -> Unit,
    private val onUpdate: (ReleaseVersion) -> Unit
) : UpdateNotifications {

    private val available: Boolean by lazy {
        runCatching {
            NotificationManager.initialize()
            NotificationManager.isAvailable()
        }.getOrDefault(false)
    }

    override fun show(version: ReleaseVersion): Boolean = available && runCatching {
        notification(
            title = "Monitee Agent $version is available",
            message = "Update the agent and the tray app.",
            onActivated = onOpen
        ) {
            button("Update") { onUpdate(version) }
        }.send() is NotificationResult.Success
    }.getOrDefault(false)
}
