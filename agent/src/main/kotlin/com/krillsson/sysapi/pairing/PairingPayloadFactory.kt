package com.krillsson.sysapi.pairing

import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.connectivity.ConnectivityCheckService
import com.krillsson.sysapi.core.metrics.NetworkMetrics
import com.krillsson.sysapi.serverid.ServerIdService
import com.krillsson.sysapi.tls.SelfSignedCertificateManager
import com.krillsson.sysapi.upnp.UpnpIgd
import com.krillsson.sysapi.util.EnvironmentUtils
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

@Component
class PairingPayloadFactory(
    private val configuration: YAMLConfigFile,
    private val serverIdService: ServerIdService,
    private val certificateManager: SelfSignedCertificateManager,
    private val connectivityCheckService: ConnectivityCheckService,
    private val upnpIgd: UpnpIgd,
    private val networkMetrics: NetworkMetrics,
    @Value("\${server.port}") private val port: Int,
    @Value("\${server.ssl.enabled:true}") private val https: Boolean
) {

    private val pairing = configuration.pairing

    fun create(): PairingPayload {
        val mapping = upnpIgd.mapping()
        return PairingPayload(
            serverId = serverIdService.serverId,
            certificateFingerprint = if (https) certificateManager.serverCertificate()?.sha256Fingerprint() else null,
            name = configuration.notifications.serverName ?: EnvironmentUtils.hostName,
            local = PairingEndpoints.local(pairing.advertise, connectivityCheckService.findLocalIp(), networkMetrics.allNetworkInterfaces(), port, https),
            remote = PairingEndpoints.remote(pairing.remote, mapping?.externalAddress, mapping?.port, https),
            username = configuration.user.username,
            password = configuration.user.password
        )
    }
}
