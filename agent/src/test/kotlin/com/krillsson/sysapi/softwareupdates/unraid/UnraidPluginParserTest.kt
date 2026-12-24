package com.krillsson.sysapi.softwareupdates.unraid

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class UnraidPluginParserTest {

    @Test
    fun `reads the plugin attributes through the entities they reference`() {
        // When
        val plugin = UnraidPluginParser.parse(pluginFile(), "fallback")

        // Then
        plugin shouldBe UnraidPlugin(
            name = "unassigned.devices",
            version = "2025.02.14",
            author = "dlandon",
            pluginUrl = pluginUrl(),
            minimumOsVersion = "6.11.0"
        )
    }

    @Test
    fun `reads plain attributes in single quotes`() {
        // Given
        val text = "<PLUGIN name='ca.backup' version='2024.03.01' pluginURL='https://example.com/ca.backup.plg'>"

        // When
        val plugin = UnraidPluginParser.parse(text, "fallback")

        // Then
        plugin shouldBe UnraidPlugin("ca.backup", "2024.03.01", null, "https://example.com/ca.backup.plg", null)
    }

    @Test
    fun `names a plugin after its file when the tag has no name`() {
        // Given
        val text = """<PLUGIN version="1.0">"""

        // When
        val plugin = UnraidPluginParser.parse(text, "nameless")

        // Then
        plugin?.name shouldBe "nameless"
    }

    @Test
    fun `reads nothing from a file without a plugin tag`() {
        // When
        val plugin = UnraidPluginParser.parse("<html><body>Not Found</body></html>", "fallback")

        // Then
        plugin shouldBe null
    }
}
