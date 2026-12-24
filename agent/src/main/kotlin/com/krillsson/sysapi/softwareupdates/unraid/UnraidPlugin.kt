package com.krillsson.sysapi.softwareupdates.unraid

data class UnraidPlugin(
    val name: String,
    val version: String?,
    val author: String?,
    val pluginUrl: String?,
    val minimumOsVersion: String?
)

object UnraidPluginParser {
    private val entityPattern = Regex("""<!ENTITY\s+(\S+)\s+(?:"([^"]*)"|'([^']*)')\s*>""")
    private val pluginTagPattern = Regex("""<PLUGIN\b([^>]*)>""")
    private val attributePattern = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val referencePattern = Regex("""&(\w+);""")
    private const val MAX_NESTING = 8

    fun parse(text: String, fallbackName: String): UnraidPlugin? {
        val entities = entityPattern.findAll(text).associate { it.groupValues[1] to (it.groups[2] ?: it.groups[3])!!.value }
        val attributes = pluginTagPattern.find(text)?.groupValues?.get(1)?.let { tag ->
            attributePattern.findAll(tag).associate { it.groupValues[1] to resolve((it.groups[2] ?: it.groups[3])!!.value, entities) }
        }
        return attributes?.let {
            UnraidPlugin(
                name = it["name"]?.takeIf { name -> name.isNotBlank() } ?: fallbackName,
                version = it["version"]?.takeIf { version -> version.isNotBlank() },
                author = it["author"]?.takeIf { author -> author.isNotBlank() },
                pluginUrl = it["pluginURL"]?.takeIf { url -> url.isNotBlank() },
                minimumOsVersion = it["min"]?.takeIf { min -> min.isNotBlank() }
            )
        }
    }

    private fun resolve(value: String, entities: Map<String, String>): String =
        (1..MAX_NESTING).fold(value) { current, _ ->
            referencePattern.replace(current) { match -> entities[match.groupValues[1]] ?: match.value }
        }
}
