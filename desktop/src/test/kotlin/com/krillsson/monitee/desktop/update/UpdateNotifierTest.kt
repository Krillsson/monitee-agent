package com.krillsson.monitee.desktop.update

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.util.prefs.Preferences

class UpdateNotifierTest {

    private class MemoryStore(var version: ReleaseVersion? = null) : NotifiedVersionStore {
        override fun read() = version
        override fun write(version: ReleaseVersion) {
            this.version = version
        }
    }

    private val shown = mutableListOf<ReleaseVersion>()
    private val preferences = Preferences.userRoot().node("com/krillsson/monitee/desktop/test-${System.nanoTime()}")

    @AfterEach
    fun tearDown() {
        preferences.removeNode()
    }

    @ParameterizedTest
    @CsvSource(
        "0.53.0, , true",
        "0.54.0, 0.53.0, true",
        "0.53.0, 0.53.0, false",
        "0.53.0, 0.54.0, false",
        ", 0.53.0, false",
        ", , false"
    )
    fun `notifies once for each newer release`(offered: String?, notified: String?, expected: Boolean) {
        // Given
        val store = MemoryStore(notified?.let(ReleaseVersion::parse))
        val notifier = UpdateNotifier(store) { shown.add(it) }

        // When
        notifier.onOffered(offered?.let(ReleaseVersion::parse))

        // Then
        shown.isNotEmpty() shouldBe expected
    }

    @Test
    fun `does not notify again for a release it already notified about`() {
        // Given
        val notifier = UpdateNotifier(MemoryStore()) { shown.add(it) }
        notifier.onOffered(ReleaseVersion(0, 53, 0))

        // When
        notifier.onOffered(ReleaseVersion(0, 53, 0))

        // Then
        shown shouldBe listOf(ReleaseVersion(0, 53, 0))
    }

    @Test
    fun `tries again later when the notification could not be shown`() {
        // Given
        val store = MemoryStore()
        val notifier = UpdateNotifier(store) { false }

        // When
        notifier.onOffered(ReleaseVersion(0, 53, 0))

        // Then
        store.version shouldBe null
    }

    @Test
    fun `remembers the notified release across restarts`() {
        // Given
        PreferencesNotifiedVersionStore(preferences).write(ReleaseVersion(0, 53, 0))

        // When
        val version = PreferencesNotifiedVersionStore(preferences).read()

        // Then
        version shouldBe ReleaseVersion(0, 53, 0)
    }

    @Test
    fun `ignores a remembered value it cannot read`() {
        // Given
        preferences.put("notifiedUpdate", "garbage")

        // When
        val version = PreferencesNotifiedVersionStore(preferences).read()

        // Then
        version shouldBe null
    }
}
