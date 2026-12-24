package com.krillsson.sysapi.smart

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@RegisterReflectionForBinding(
    SmartData.Hdd::class,
    SmartData.SataSsd::class,
    SmartData.Nvme::class,
    SmartData.SmartAttribute::class,
)
class SmartNativeHints
