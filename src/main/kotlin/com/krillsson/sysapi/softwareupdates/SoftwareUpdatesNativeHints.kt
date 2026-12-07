package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.graphql.domain.InstalledApplicationsAvailable
import com.krillsson.sysapi.graphql.domain.InstalledApplicationsUnavailable
import com.krillsson.sysapi.graphql.domain.OperatingSystemUpdateChecked
import com.krillsson.sysapi.graphql.domain.OperatingSystemUpdateUnavailable
import com.krillsson.sysapi.graphql.domain.SoftwareUpdatesAvailable
import com.krillsson.sysapi.graphql.domain.SoftwareUpdatesUnavailable
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@RegisterReflectionForBinding(
    InstalledApplicationsAvailable::class,
    InstalledApplicationsUnavailable::class,
    SoftwareUpdatesAvailable::class,
    SoftwareUpdatesUnavailable::class,
    OperatingSystemUpdateChecked::class,
    OperatingSystemUpdateUnavailable::class,
    InstalledApplication::class,
    SoftwareUpdate::class,
    UpdateClassification::class,
)
class SoftwareUpdatesNativeHints
