package com.krillsson.sysapi.softwareupdates

import org.springframework.stereotype.Component
import java.io.File

@Component
class ContainerDetector {
    fun isInContainer(): Boolean = File("/.dockerenv").exists() || File("/run/.containerenv").exists()
}
