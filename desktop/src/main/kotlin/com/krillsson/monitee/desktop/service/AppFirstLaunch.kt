package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.process.CommandRunner
import java.io.File
import java.util.prefs.Preferences

interface FirstLaunchStore {
    fun done(): Boolean
    fun markDone()
}

class AppFirstLaunch(
    private val store: FirstLaunchStore,
    private val runner: CommandRunner,
    private val helper: File,
    private val zipServiceInstalled: Boolean
) {

    fun run() {
        val status = when {
            store.done() -> null
            else -> runner.run(listOf(helper.path, "status")).stdout.trim()
        }
        if (status != null && status != AppServiceController.NOT_FOUND) {
            runner.run(listOf(helper.path, "register-login-item"))
            if (!zipServiceInstalled && status == AppServiceController.NOT_REGISTERED) {
                runner.run(listOf(helper.path, "register"))
            }
            store.markDone()
        }
    }
}

class PreferencesFirstLaunchStore(
    private val preferences: Preferences = Preferences.userRoot().node("com/krillsson/monitee/desktop")
) : FirstLaunchStore {

    override fun done(): Boolean = preferences.getBoolean(KEY, false)

    override fun markDone() {
        preferences.putBoolean(KEY, true)
        preferences.flush()
    }

    private companion object {
        const val KEY = "appServiceSetUp"
    }
}
