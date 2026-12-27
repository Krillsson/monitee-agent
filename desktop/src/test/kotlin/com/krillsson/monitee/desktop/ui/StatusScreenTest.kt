package com.krillsson.monitee.desktop.ui

import com.krillsson.monitee.desktop.update.ReleaseVersion
import com.krillsson.monitee.desktop.update.UpdateProgress
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class StatusScreenTest {

    private val current = ReleaseVersion(0, 52, 0)

    @Test
    fun `describes the update in each step`() {
        // Given
        val steps = listOf(UpdateProgress.Idle, UpdateProgress.Working, UpdateProgress.Failed("The update was not authorised"))

        // When
        val shown = steps.map { updateDetail(current, it) to updateButtonLabel(it) }

        // Then
        shown shouldBe listOf(
            "You have 0.52.0. Updates the agent and this app." to "Update now",
            "Downloading and installing. The agent restarts when it is done." to "Update now",
            "The update was not authorised" to "Try again"
        )
    }

    @Test
    fun `leaves out the current version when it is unknown`() {
        // When
        val detail = updateDetail(null, UpdateProgress.Idle)

        // Then
        detail shouldBe "Updates the agent and this app."
    }
}
