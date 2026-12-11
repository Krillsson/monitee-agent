package com.krillsson.sysapi.bash

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@RegisterReflectionForBinding(
    SmartCtl.Output::class,
    SystemCtl.ListServicesOutput::class,
    SystemCtl.ListServicesOutput.Item::class,
    JournalCtl.JournalForServiceOutput::class,
    JournalCtl.JournalForServiceOutput.Line::class,
)
class BashNativeHints
