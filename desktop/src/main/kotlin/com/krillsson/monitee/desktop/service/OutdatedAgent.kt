package com.krillsson.monitee.desktop.service

import com.krillsson.monitee.desktop.status.AgentStatus
import com.krillsson.monitee.desktop.status.DisplayStatus
import com.krillsson.monitee.desktop.update.ReleaseVersion

class OutdatedAgent(private val controller: ServiceController, private val appVersion: ReleaseVersion?) {

    private var restarted = false

    fun needsRestart(status: AgentStatus): Boolean {
        val agentVersion = status.lifecycle?.version?.let(ReleaseVersion::parse)
        val needed = !restarted &&
            controller is AppServiceController &&
            status.display == DisplayStatus.RUNNING &&
            agentVersion != null && appVersion != null && agentVersion < appVersion
        restarted = restarted || needed
        return needed
    }
}
