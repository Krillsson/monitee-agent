package com.krillsson.sysapi.softwareupdates

import com.krillsson.sysapi.graphql.domain.InstalledApplicationsAvailable
import com.krillsson.sysapi.graphql.domain.InstalledApplicationsUnavailable
import com.krillsson.sysapi.graphql.domain.OperatingSystemUpdateChecked
import com.krillsson.sysapi.graphql.domain.OperatingSystemUpdateUnavailable
import com.krillsson.sysapi.graphql.domain.SoftwareUpdatesAvailable
import com.krillsson.sysapi.graphql.domain.SoftwareUpdatesUnavailable
import com.krillsson.sysapi.softwareupdates.unraid.UnraidHost
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.annotation.RegisterReflection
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

@Configuration(proxyBeanMethods = false)
@RegisterReflection(classes = [UnraidHost::class], memberCategories = [MemberCategory.INVOKE_DECLARED_CONSTRUCTORS])
class SoftwareUpdatesConstructorHints
