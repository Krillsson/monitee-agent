package com.krillsson.sysapi

import com.krillsson.sysapi.config.*
import com.krillsson.sysapi.tls.CertificateNamesCreator
import com.krillsson.sysapi.tls.SelfSignedCertificateManager
import com.krillsson.sysapi.launcher.LaunchCommand
import com.krillsson.sysapi.launcher.LauncherHandshake
import com.krillsson.sysapi.launcher.NativeSelfTest
import com.krillsson.sysapi.launcher.StartupFailure
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.jvm.JvmMetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.logging.logback.LogbackMetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.system.SystemMetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration
import org.springframework.boot.jdbc.autoconfigure.metrics.DataSourcePoolMetricsAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.startup.StartupTimeMetricsListenerAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.task.TaskExecutorMetricsAutoConfiguration
import org.springframework.boot.tomcat.autoconfigure.metrics.TomcatMetricsAutoConfiguration
import org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration
import org.springframework.boot.graphql.autoconfigure.observation.GraphQlObservationAutoConfiguration
import org.springframework.boot.webmvc.autoconfigure.WebMvcObservationAutoConfiguration
import org.springframework.boot.micrometer.metrics.autoconfigure.ssl.SslMetricsAutoConfiguration
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.data.autoconfigure.web.DataWebAutoConfiguration
import org.springframework.boot.graphql.autoconfigure.data.GraphQlQueryByExampleAutoConfiguration
import org.springframework.boot.graphql.autoconfigure.data.GraphQlReactiveQueryByExampleAutoConfiguration
import org.springframework.boot.http.codec.autoconfigure.CodecsAutoConfiguration
import org.springframework.boot.servlet.autoconfigure.MultipartAutoConfiguration
import org.springframework.boot.websocket.autoconfigure.servlet.WebSocketMessagingAutoConfiguration
import org.springframework.boot.runApplication
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ImportRuntimeHints
import org.springframework.core.NativeDetector
import kotlin.system.exitProcess


@SpringBootApplication(
    scanBasePackages = ["com.krillsson.sysapi"],
    exclude = [
        MetricsAutoConfiguration::class,
        CompositeMeterRegistryAutoConfiguration::class,
        SimpleMetricsExportAutoConfiguration::class,
        JvmMetricsAutoConfiguration::class,
        SystemMetricsAutoConfiguration::class,
        TomcatMetricsAutoConfiguration::class,
        LogbackMetricsAutoConfiguration::class,
        DataSourcePoolMetricsAutoConfiguration::class,
        TaskExecutorMetricsAutoConfiguration::class,
        StartupTimeMetricsListenerAutoConfiguration::class,
        ObservationAutoConfiguration::class,
        GraphQlObservationAutoConfiguration::class,
        WebMvcObservationAutoConfiguration::class,
        SslMetricsAutoConfiguration::class,
        GraphQlQueryByExampleAutoConfiguration::class,
        GraphQlReactiveQueryByExampleAutoConfiguration::class,
        CodecsAutoConfiguration::class,
        DataWebAutoConfiguration::class,
        MultipartAutoConfiguration::class,
        WebSocketMessagingAutoConfiguration::class,
        UserDetailsServiceAutoConfiguration::class,
    ]
)
@ImportRuntimeHints(RuntimeHint::class)
// https://www.graalvm.org/latest/reference-manual/native-image/dynamic-features/JNI/
// Failed to parse docker config.json
class SysAPIApplication {

    @Bean
    fun postStartupHook(
        selfSignedCertificateManager: SelfSignedCertificateManager,
        certificateNamesCreator: CertificateNamesCreator,
        config: YAMLConfigFile
    ): ApplicationRunner =
        ApplicationRunner {
            selfSignedCertificateManager.start(certificateNamesCreator, config.selfSignedCertificates)
        }
}

fun main(args: Array<String>) {
    val inNativeImage = NativeDetector.inNativeImage()
    LaunchCommand.run(args, System.out, inNativeImage) { NativeSelfTest.forThisHost() }?.let { exitProcess(it) }
    LauncherHandshake.fromEnvironment(inNativeImage).exitWhenLauncherExits()
    System.setProperty("spring.graphql.websocket.path", "/graphql");
    try {
        runApplication<SysAPIApplication>(*args) {
            setDefaultProperties(ConfigurationFileLocation.defaultProperties())
        }
    } catch (failure: Throwable) {
        val exitCode = StartupFailure.exitCode(failure, inNativeImage) ?: throw failure
        System.err.println("Startup failed on a native-image limitation, exiting with $exitCode so the launcher can fall back to the JVM")
        exitProcess(exitCode)
    }
}
