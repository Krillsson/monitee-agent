package com.krillsson.sysapi.localapi

import com.krillsson.sysapi.BuildConfig
import com.krillsson.sysapi.pairing.PairingPayloadFactory
import com.krillsson.sysapi.serverid.ServerIdService
import com.krillsson.sysapi.updatechecker.UpdateChecker
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class LifecycleEventResponse(val timestamp: String, val state: String)

data class LifecycleResponse(
    val version: String,
    val serverId: String,
    val state: String,
    val since: String,
    val events: List<LifecycleEventResponse>,
    val availableUpdate: String?
)

data class PairingResponse(val uri: String?)

@RestController
@RequestMapping("/local")
class LocalApiController(
    private val lifecycle: AgentLifecycle,
    private val serverIdService: ServerIdService,
    private val pairingPayloadFactory: PairingPayloadFactory,
    private val updateChecker: UpdateChecker
) {

    @GetMapping("/lifecycle")
    fun lifecycle(): LifecycleResponse {
        val current = lifecycle.current
        return LifecycleResponse(
            version = BuildConfig.APP_VERSION,
            serverId = serverIdService.serverId.toString(),
            state = current.state.name,
            since = current.timestamp.toString(),
            events = lifecycle.events().map { LifecycleEventResponse(it.timestamp.toString(), it.state.name) },
            availableUpdate = updateChecker.availableVersion
        )
    }

    @GetMapping("/pairing")
    fun pairing(): PairingResponse {
        val payload = pairingPayloadFactory.create().fitting()
        return PairingResponse(uri = if (payload.hasEndpoints) payload.toUri() else null)
    }
}
