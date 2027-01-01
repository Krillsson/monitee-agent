package com.krillsson.sysapi.docker

import com.github.dockerjava.api.model.AuthConfig
import com.krillsson.sysapi.core.domain.docker.ComposeLabels
import com.krillsson.sysapi.core.domain.docker.Container
import com.krillsson.sysapi.core.domain.docker.ContainerUpdateEligibility
import com.krillsson.sysapi.core.domain.docker.ContainerUpdateStep
import com.krillsson.sysapi.core.history.series.ContainerMetricExtractor
import com.krillsson.sysapi.core.history.series.MetricResolution
import com.krillsson.sysapi.core.history.series.MetricSeriesBucketRepository
import com.krillsson.sysapi.core.monitoring.MonitorManager
import com.krillsson.sysapi.core.monitoring.event.EventManager
import com.krillsson.sysapi.docker.updates.ContainerUpdateChecker
import com.krillsson.sysapi.docker.updates.ImageReference
import com.krillsson.sysapi.docker.updates.RegistryClient
import com.krillsson.sysapi.util.logger
import org.springframework.stereotype.Service

@Service
class ContainerRecreateService(
    private val containerService: ContainerService,
    private val dockerClient: DockerClient,
    private val registryClient: RegistryClient,
    private val containerUpdateChecker: ContainerUpdateChecker,
    private val selfContainer: SelfContainer,
    private val seriesRepository: MetricSeriesBucketRepository,
    private val monitorManager: MonitorManager,
    private val eventManager: EventManager
) {
    companion object {
        private const val SWARM_SERVICE_LABEL = "com.docker.swarm.service.id"
        private const val SHARED_NETWORK_NAMESPACE_MODE_PREFIX = "container:"
    }

    private val logger by logger()

    sealed interface Preparation {
        data class Ready(
            val containerId: String,
            val name: String,
            val imageRef: String,
            val composeProject: String?,
            val pull: ContainerRecreator.ImagePull?
        ) : Preparation

        data class Rejected(val reason: String) : Preparation
        object Unavailable : Preparation
    }

    fun prepare(containerId: String, pullImage: Boolean): Preparation {
        if (containerService.status != Status.Available) {
            return Preparation.Unavailable
        }

        val container = containerService.container(containerId)
            ?: return Preparation.Rejected("No container with id $containerId")
        val name = container.names.firstOrNull()?.removePrefix("/") ?: containerId

        ineligibleReason(container)?.let { reason ->
            if (selfContainer.isSelf(container.id)) {
                logger.warn(
                    "Refusing to update {} ({}): monitee-agent runs in it and would be stopped before it could finish",
                    name,
                    containerId
                )
            }
            return Preparation.Rejected(reason)
        }

        val pull = if (pullImage) {
            val reference = ImageReference.parse(container.image)
                ?: return Preparation.Rejected("${container.image} is not a registry image reference")
            reference.asImagePull()
        } else {
            null
        }

        return Preparation.Ready(
            containerId = containerId,
            name = name,
            imageRef = container.image,
            composeProject = container.labels[ComposeLabels.PROJECT],
            pull = pull
        )
    }

    fun updateEligibility(container: Container): ContainerUpdateEligibility {
        val reason = ineligibleReason(container)
        return ContainerUpdateEligibility(updatable = reason == null, reason = reason)
    }

    private fun ineligibleReason(container: Container): String? {
        val name = container.names.firstOrNull()?.removePrefix("/") ?: container.id

        if (selfContainer.isSelf(container.id)) {
            return "$name is running monitee-agent itself, which cannot survive being replaced mid-update. Update it from the host instead"
        }

        if (container.labels.containsKey(SWARM_SERVICE_LABEL)) {
            return "$name is managed by Swarm, update its service instead"
        }

        // A container's network mode names the container providing its network by id, so the
        // containers on this one's network cannot be moved over to the replacement and would be
        // left without a network for as long as they exist.
        val dependents = containerService.containers()
            .filter { it.hostConfig.networkMode == "$SHARED_NETWORK_NAMESPACE_MODE_PREFIX${container.id}" }
            .map { it.names.firstOrNull()?.removePrefix("/") ?: it.id }
        if (dependents.isNotEmpty()) {
            return "$name's network is used by ${dependents.joinToString()}, which cannot follow it to a new container"
        }

        return null
    }

    fun recreate(prepared: Preparation.Ready, listener: ContainerRecreator.Listener): RecreateContainerResult {
        logger.info("Recreating container {} ({})", prepared.name, prepared.containerId)
        return when (val result = dockerClient.recreateContainer(prepared.containerId, prepared.pull, listener)) {
            is ContainerRecreator.Result.Failed -> RecreateContainerResult.Failed(
                result.step,
                result.reason,
                result.rolledBack
            )

            is ContainerRecreator.Result.Success -> {
                followContainer(prepared.containerId, result.containerId, listener)
                removeReplacedImage(result.replacedImageId, listener)
                RecreateContainerResult.Success(result.containerId, prepared.composeProject)
            }
        }
    }

    private fun followContainer(
        oldContainerId: String,
        newContainerId: String,
        listener: ContainerRecreator.Listener
    ) {
        listener.onStep(ContainerUpdateStep.MOVING_MONITORS_AND_HISTORY)
        containerService.invalidateContainersCache()
        containerService.container(newContainerId)?.let { replacement ->
            containerUpdateChecker.containerReplaced(oldContainerId, replacement)
        }
        monitorManager.replaceMonitoredItemId(oldContainerId, newContainerId)
        eventManager.replaceMonitoredItemId(oldContainerId, newContainerId)
        seriesRepository.moveItem(
            MetricResolution.entries,
            ContainerMetricExtractor.metrics,
            oldContainerId,
            newContainerId
        )

        listener.onStep(ContainerUpdateStep.REMOVING_REPLACED_CONTAINER)
        dockerClient.removeContainer(oldContainerId)
        containerService.invalidateContainersCache()
    }

    private fun removeReplacedImage(imageId: String?, listener: ContainerRecreator.Listener) {
        if (imageId == null || !dockerClient.isImageOrphaned(imageId)) {
            return
        }
        listener.onStep(ContainerUpdateStep.REMOVING_REPLACED_IMAGE)
        dockerClient.removeImage(imageId)
    }

    private fun ImageReference.asImagePull(): ContainerRecreator.ImagePull {
        val repository = if (registry == ImageReference.DOCKER_HUB_REGISTRY) repository else "$registry/$repository"
        return ContainerRecreator.ImagePull(
            repository = repository,
            tag = digest ?: tag,
            authConfig = registryClient.credentialsFor(this)?.let { credentials ->
                AuthConfig()
                    .withRegistryAddress(if (registry == ImageReference.DOCKER_HUB_REGISTRY) AuthConfig.DEFAULT_SERVER_ADDRESS else registry)
                    .withUsername(credentials.username)
                    .withPassword(credentials.password)
            }
        )
    }
}
