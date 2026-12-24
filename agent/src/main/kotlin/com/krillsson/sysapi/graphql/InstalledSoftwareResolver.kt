package com.krillsson.sysapi.graphql

import com.krillsson.sysapi.core.domain.system.OperatingSystem
import com.krillsson.sysapi.graphql.domain.InstalledApplicationsInfo
import com.krillsson.sysapi.graphql.domain.OperatingSystemUpdateInfo
import com.krillsson.sysapi.graphql.domain.asOperatingSystemUpdateInfo
import com.krillsson.sysapi.graphql.domain.SoftwareUpdatesInfo
import com.krillsson.sysapi.graphql.domain.System
import com.krillsson.sysapi.graphql.domain.asInstalledApplicationsInfo
import com.krillsson.sysapi.graphql.domain.asSoftwareUpdatesInfo
import com.krillsson.sysapi.softwareupdates.InstalledApplication
import com.krillsson.sysapi.softwareupdates.InstalledSoftware
import com.krillsson.sysapi.softwareupdates.InstalledSoftwareService
import com.krillsson.sysapi.softwareupdates.OperatingSystemUpdateService
import com.krillsson.sysapi.softwareupdates.SoftwareUpdate
import org.springframework.graphql.data.method.annotation.SchemaMapping
import org.springframework.stereotype.Controller

@Controller
class InstalledSoftwareResolver(
    private val installedSoftwareService: InstalledSoftwareService,
    private val operatingSystemUpdateService: OperatingSystemUpdateService
) {

    @SchemaMapping(typeName = "System")
    fun installedApplications(system: System): InstalledApplicationsInfo =
        installedSoftwareService.status().asInstalledApplicationsInfo()

    @SchemaMapping(typeName = "System")
    fun softwareUpdates(system: System): SoftwareUpdatesInfo =
        installedSoftwareService.status().asSoftwareUpdatesInfo()

    @SchemaMapping(typeName = "OperatingSystem")
    fun update(operatingSystem: OperatingSystem): OperatingSystemUpdateInfo =
        operatingSystemUpdateService.status().asOperatingSystemUpdateInfo()

    @SchemaMapping(typeName = "InstalledApplication")
    fun update(application: InstalledApplication): SoftwareUpdate? = installedSoftware()?.updateFor(application)

    @SchemaMapping(typeName = "SoftwareUpdate")
    fun installedApplication(update: SoftwareUpdate): InstalledApplication? = installedSoftware()?.applicationFor(update)

    private fun installedSoftware(): InstalledSoftware? =
        (installedSoftwareService.status() as? InstalledSoftwareService.Status.Available)?.software
}
