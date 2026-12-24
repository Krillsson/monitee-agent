package com.krillsson.sysapi.docker.updates

import com.krillsson.sysapi.config.ContainerUpdateCheckConfiguration
import com.krillsson.sysapi.config.ContainerUpdateNotifyStyle
import com.krillsson.sysapi.config.DockerConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.genericevents.ContainerImageUpdateAvailable
import com.krillsson.sysapi.core.genericevents.GenericEvent
import com.krillsson.sysapi.core.genericevents.GenericEventRepository
import com.krillsson.sysapi.docker.ContainerService
import com.krillsson.sysapi.docker.DockerClient
import com.krillsson.sysapi.docker.Status
import com.krillsson.sysapi.docker.container
import com.krillsson.sysapi.notifications.NotificationEventType
import com.krillsson.sysapi.notifications.log.NotificationDelivery
import com.krillsson.sysapi.notifications.log.NotificationLogEntryEntity
import com.krillsson.sysapi.notifications.notificationManagerRecordingTo
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.util.UUID

class ContainerUpdateCheckerTest {

    private val logged = mutableListOf<NotificationLogEntryEntity>()
    private val events = mutableListOf<GenericEvent>()
    private var containers = listOf(container("nginx-id", "nginx"))
    private var remote: RegistryClient.DigestResult = RegistryClient.DigestResult.Found("sha256:new")

    private val containerService = mockk<ContainerService> {
        every { status } returns Status.Available
        every { containers() } answers { containers }
    }
    private val dockerClient = mockk<DockerClient> {
        every { inspectImage(any()) } returns DockerClient.ImageInspection(
            repoDigests = listOf("nginx@sha256:old"),
            repoTags = listOf("nginx:1.25")
        )
    }
    private val registryClient = mockk<RegistryClient> {
        every { remoteDigest(any()) } answers { remote }
    }
    private val genericEventRepository = mockk<GenericEventRepository> {
        every { read() } answers { events.toList() }
        every { add(any()) } answers { events += firstArg<GenericEvent>() }
        every { removeById(any()) } answers { events.removeIf { it.id == firstArg<UUID>() } }
    }

    private fun checker(
        notify: Boolean = true,
        notifyStyle: ContainerUpdateNotifyStyle = ContainerUpdateNotifyStyle.EVERY_CONTAINER
    ) = ContainerUpdateChecker(
        containerService,
        dockerClient,
        registryClient,
        genericEventRepository,
        notificationManagerRecordingTo(logged),
        mockk<YAMLConfigFile> {
            every { docker } returns DockerConfiguration(
                updateCheck = ContainerUpdateCheckConfiguration(
                    notify = notify,
                    notifyStyle = notifyStyle,
                    intervalMinutes = 0
                )
            )
        }
    )

    private fun loggedKinds() = logged.map { it.kind to it.delivery }

    @ParameterizedTest
    @CsvSource(
        "EVERY_CONTAINER, true, SENT",
        "EVERY_CONTAINER, false, RECORDED_ONLY",
        "DAILY_DIGEST, true, RECORDED_ONLY",
        "DAILY_DIGEST, false, RECORDED_ONLY"
    )
    fun `logs a container falling behind whether or not it notifies`(
        notifyStyle: ContainerUpdateNotifyStyle,
        notify: Boolean,
        expected: NotificationDelivery
    ) {
        // When
        checker(notify, notifyStyle).run()

        // Then
        loggedKinds() shouldBe listOf(NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE to expected)
        logged.single().containerName shouldBe "nginx"
        logged.single().imageRef shouldBe "nginx:1.25"
    }

    @Test
    fun `logs an update being applied once the container runs the latest image`() {
        // Given
        val checker = checker()
        checker.run()
        val event = events.single() as ContainerImageUpdateAvailable

        // When
        remote = RegistryClient.DigestResult.Found("sha256:old")
        checker.run()

        // Then
        loggedKinds() shouldBe listOf(
            NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE to NotificationDelivery.SENT,
            NotificationEventType.CONTAINER_IMAGE_UPDATE_APPLIED to NotificationDelivery.RECORDED_ONLY
        )
        logged.last().eventId shouldBe event.id
        logged.last().containerId shouldBe "nginx-id"
        events.shouldBeEmpty()
    }

    @Test
    fun `logs an update being applied when the agent recreates the container onto the latest image`() {
        // Given
        val checker = checker()
        checker.run()
        val event = events.single() as ContainerImageUpdateAvailable
        every { dockerClient.inspectImage("sha256:replacement-id") } returns DockerClient.ImageInspection(
            repoDigests = listOf("nginx@sha256:new"),
            repoTags = listOf("nginx:1.25")
        )

        // When
        checker.containerReplaced("nginx-id", container("replacement-id", "nginx"))

        // Then
        logged.last().kind shouldBe NotificationEventType.CONTAINER_IMAGE_UPDATE_APPLIED
        logged.last().eventId shouldBe event.id
        logged.last().containerId shouldBe "replacement-id"
    }

    @Test
    fun `logs nothing more when a container with an update disappears`() {
        // Given
        val checker = checker()
        checker.run()

        // When
        containers = emptyList()
        checker.run()

        // Then
        loggedKinds() shouldBe listOf(NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE to NotificationDelivery.SENT)
        events.shouldBeEmpty()
    }

    @Test
    fun `logs no applied update when the registry cannot be reached`() {
        // Given
        val checker = checker()
        checker.run()

        // When
        remote = RegistryClient.DigestResult.Failed("timeout")
        checker.run()

        // Then
        loggedKinds() shouldBe listOf(NotificationEventType.CONTAINER_IMAGE_UPDATE_AVAILABLE to NotificationDelivery.SENT)
    }
}
