package com.krillsson.sysapi.pairing

import com.krillsson.sysapi.USER_CONFIG
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.docker.SelfContainer
import com.krillsson.sysapi.util.logger
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class PairingQrPrinter(
    private val configuration: YAMLConfigFile,
    private val payloadFactory: PairingPayloadFactory,
    private val selfContainer: SelfContainer
) {

    private val logger by logger()

    private val pairing = configuration.pairing

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        if (pairing.printQrOnStartup) {
            try {
                print(payloadFactory.create().fitting())
            } catch (exception: Exception) {
                logger.warn("Could not print the pairing QR code", exception)
            }
        }
    }

    private fun print(payload: PairingPayload) {
        when {
            payload.hasEndpoints -> {
                val qrCode = QrCodeText.render(QrCodeText.encode(payload.toUri()))
                logger.info("Scan this with the Monitee app to add the server. It carries the username and password, set pairing.printQrOnStartup in $USER_CONFIG to false to stop printing it\n$qrCode")
                logHints()
            }

            else -> logger.warn("Found no address to put in the pairing QR code, set pairing.advertise in $USER_CONFIG")
        }
    }

    private fun logHints() {
        if (selfContainer.isInContainer() && pairing.advertise.isEmpty()) {
            logger.info("On a bridge network the QR code carries the container's address. Set pairing.advertise in $USER_CONFIG to the host's IP and published port")
        }
        if (configuration.user.hasDefaultPassword) {
            logger.warn("user.password in $USER_CONFIG is still the default one. Change it before exposing the agent outside this machine")
        }
    }
}
