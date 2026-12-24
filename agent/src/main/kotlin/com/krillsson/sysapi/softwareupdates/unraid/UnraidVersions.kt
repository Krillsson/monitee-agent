package com.krillsson.sysapi.softwareupdates.unraid

object UnraidVersions {
    private val versionLine = Regex("""^version="?([^"\s]+)"?\s*$""")
    private val parts = Regex("""[^0-9A-Za-z]+""")

    fun fromVarIni(lines: List<String>): String? =
        lines.firstNotNullOfOrNull { versionLine.find(it.trim())?.groupValues?.get(1) }

    fun isPluginNewer(available: String, installed: String): Boolean = available > installed

    fun compare(left: String, right: String): Int {
        val leftParts = left.split(parts)
        val rightParts = right.split(parts)
        return (0 until maxOf(leftParts.size, rightParts.size))
            .map { index -> comparePart(leftParts.getOrElse(index) { "0" }, rightParts.getOrElse(index) { "0" }) }
            .firstOrNull { it != 0 }
            ?: 0
    }

    private fun comparePart(left: String, right: String): Int {
        val leftNumber = left.toLongOrNull()
        val rightNumber = right.toLongOrNull()
        return when {
            leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
            else -> left.compareTo(right)
        }
    }
}
