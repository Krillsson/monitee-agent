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
        if (!store.done()) {
            val status = status()
            val loginItem = runner.run(listOf(helper.path, "register-login-item"))
            if (!zipServiceInstalled && status in UNREGISTERED) {
                runner.run(listOf(helper.path, "register"))
            }
            if (loginItem.succeeded || status() != AppServiceController.NOT_FOUND) {
                store.markDone()
            }
        }
    }

    private fun status(): String = runner.run(listOf(helper.path, "status")).stdout.trim()

    private companion object {
        val UNREGISTERED = setOf(AppServiceController.NOT_REGISTERED, AppServiceController.NOT_FOUND)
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
