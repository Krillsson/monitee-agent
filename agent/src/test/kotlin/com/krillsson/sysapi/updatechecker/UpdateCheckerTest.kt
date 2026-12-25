package com.krillsson.sysapi.updatechecker

import com.krillsson.sysapi.config.UpdateCheckConfiguration
import com.krillsson.sysapi.config.YAMLConfigFile
import com.krillsson.sysapi.core.genericevents.GenericEventRepository
import com.krillsson.sysapi.notifications.NotificationManager
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import retrofit2.Call
import retrofit2.Response
import java.io.IOException

class UpdateCheckerTest {

    private val config: YAMLConfigFile = mockk { every { updateCheck } returns UpdateCheckConfiguration() }
    private val repository: GenericEventRepository = mockk(relaxed = true) { every { read() } returns emptyList() }
    private val githubApiService: GithubApiService = mockk()
    private val checker = UpdateChecker(config, repository, githubApiService, mockk(relaxed = true))

    @Test
    fun `offers a newer release`() {
        // Given
        githubAnswers("999.0.0")

        // When
        checker.run()

        // Then
        checker.availableVersion shouldBe "999.0.0"
    }

    @Test
    fun `withdraws the offer once the release is no longer newer`() {
        // Given
        githubAnswers("999.0.0")
        checker.run()
        githubAnswers("0.0.1")

        // When
        checker.run()

        // Then
        checker.availableVersion shouldBe null
    }

    @Test
    fun `keeps the offer while GitHub cannot be reached`() {
        // Given
        githubAnswers("999.0.0")
        checker.run()
        val call: Call<ApiResponse> = mockk { every { execute() } throws IOException("offline") }
        every { githubApiService.getReleases(any(), any()) } returns call

        // When
        checker.run()

        // Then
        checker.availableVersion shouldBe "999.0.0"
    }

    @Test
    fun `offers nothing when the update check is off`() {
        // Given
        every { config.updateCheck } returns UpdateCheckConfiguration(enabled = false)
        githubAnswers("999.0.0")

        // When
        checker.run()

        // Then
        checker.availableVersion shouldBe null
    }

    private fun githubAnswers(tag: String) {
        val releases = ApiResponse().apply {
            add(ApiResponse.Release("notes", "2026-12-25T10:00:00Z", 1, tag, "2026-12-25T10:00:00Z", tag, "https://api.github.com/repos/krillsson/monitee-agent/releases/1", ""))
        }
        val call: Call<ApiResponse> = mockk { every { execute() } returns Response.success(releases) }
        every { githubApiService.getReleases(any(), any()) } returns call
    }
}
