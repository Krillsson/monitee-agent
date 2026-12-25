package com.krillsson.sysapi.upnp

import com.krillsson.sysapi.USER_CONFIG
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.util.logger
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.bitlet.weupnp.GatewayDevice
import org.bitlet.weupnp.PortMappingEntry
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext
import org.springframework.stereotype.Service
import java.net.InetAddress

@Service
class UpnpIgd(
    private val configuration: YAMLConfigFile,
    private val serverApplicationContext: ServletWebServerApplicationContext,
    private val gatewayLocator: GatewayLocator,
    ) {

    private val logger by logger()

    private var mappedGateway: GatewayDevice? = null

    @Volatile
    private var mapping: Mapping? = null

    data class Mapping(val externalAddress: InetAddress?, val port: Int)

    companion object {
        private const val PROTOCOL = "TCP"
    }

    @PostConstruct
    fun start() {
        when {
            !configuration.upnp.enabled -> Unit
            configuration.user.hasDefaultPassword -> logger.warn("Not opening the HTTPS port with UPnP-IGD while user.password in $USER_CONFIG is the default one")
            else -> mapHttpsPort()
        }
    }

    private fun mapHttpsPort() {
        try {
            httpsPort().let { port ->
                getActiveGateway()?.let { activeGW ->
                    logger.info("Attempting to open $port using UPnP-IGD")
                    val localAddress = activeGW.localAddress
                    when (checkPortAvailability(activeGW, port)) {
                        PortMappingAvailability.Available -> {
                            if (requestPortMapping(activeGW, port, localAddress)) {
                                mapped(activeGW, port)
                            }
                        }

                        PortMappingAvailability.AlreadyMappedToThisDevice -> mapped(activeGW, port)
                        PortMappingAvailability.AlreadyMappedToAnotherDevice -> Unit
                    }
                }
            }
        } catch (exception: Exception) {
            logger.error("Error occurred while performing UPnP-IGD mapping", exception)
        }
    }

    fun mapping(): Mapping? = mapping

    private fun mapped(gateway: GatewayDevice, port: Int) {
        mappedGateway = gateway
        mapping = Mapping(externalAddress(gateway), port)
    }

    private fun externalAddress(gateway: GatewayDevice): InetAddress? = try {
        gateway.externalIPAddress?.let { InetAddress.getByName(it) }
    } catch (exception: Exception) {
        logger.info("Gateway did not tell its external address: ${exception.message}")
        null
    }

    private fun requestPortMapping(
        activeGW: GatewayDevice,
        port: Int,
        localAddress: InetAddress
    ): Boolean {
        logger.info("Requesting static lease for ${localAddress.hostAddress} internal: $PROTOCOL/$port external: $PROTOCOL/$port")
        val mappingResult = activeGW.addPortMapping(
            /* externalPort = */ port,
            /* internalPort = */ port,
            /* internalClient = */ localAddress.hostAddress,
            /* protocol = */ PROTOCOL,
            /* description = */ "sys-API https port"
        )
        if (mappingResult) {
            logger.info("Mapping request successful")
        } else {
            logger.info("Mapping request failed")
        }
        return mappingResult
    }

    enum class PortMappingAvailability {
        Available,
        AlreadyMappedToThisDevice,
        AlreadyMappedToAnotherDevice
    }

    private fun checkPortAvailability(activeGW: GatewayDevice, port: Int): PortMappingAvailability {
        logger.info("Querying gateway availability for port $port")
        val localAddress = activeGW.localAddress
        val portMapping = PortMappingEntry()
        val alreadyMapped = activeGW.getSpecificPortMappingEntry(port, PROTOCOL, portMapping)
        val mappedToThisDevice = portMapping.internalClient == localAddress.hostAddress
        return when {
            alreadyMapped && mappedToThisDevice -> {
                logger.info("Port $port is already mapped to this device")
                PortMappingAvailability.AlreadyMappedToThisDevice
            }

            alreadyMapped -> {
                logger.info("Port $port is already mapped to another device: ${portMapping.internalClient} / ${portMapping.portMappingDescription}")
                PortMappingAvailability.AlreadyMappedToAnotherDevice
            }

            else -> {
                logger.info("Port $port is available")
                PortMappingAvailability.Available
            }
        }
    }

    private fun getActiveGateway(): GatewayDevice? {
        val activeGW = gatewayLocator.find()
        return if (null != activeGW) {
            logger.info("Using gateway: " + activeGW.friendlyName)
            activeGW
        } else {
            logger.info("No active gateway device found")
            null
        }
    }

    @PreDestroy
    fun stop() {
        val device = mappedGateway ?: return
        try {
            val port = httpsPort()
            logger.info("Releasing static lease to $port")
            device.deletePortMapping(port, PROTOCOL)
            mappedGateway = null
            mapping = null
        } catch (exception: Exception) {
            logger.error("Error occurred while releasing UPnP-IGD mapping", exception)
        }
    }

    private fun httpsPort(): Int {
        return serverApplicationContext.getBean(TomcatServletWebServerFactory::class.java).port
    }
}