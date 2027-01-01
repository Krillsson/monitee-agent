package com.krillsson.monitee.desktop.update

data class ReleaseVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<ReleaseVersion> {

    override fun compareTo(other: ReleaseVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("""(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

        fun parse(text: String): ReleaseVersion? =
            pattern.matchEntire(text.trim())?.destructured?.let { (major, minor, patch) ->
                ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
            }

        fun ofThisApp(): ReleaseVersion? =
            ReleaseVersion::class.java.getResourceAsStream("/version.properties")
                ?.use { stream -> java.util.Properties().apply { load(stream) } }
                ?.getProperty("version")
                ?.let(::parse)
    }
}

fun offeredUpdate(availableUpdate: String?, current: ReleaseVersion?): ReleaseVersion? {
    val available = availableUpdate?.let(ReleaseVersion::parse)
    return when {
        available == null || current == null -> null
        available > current -> available
        else -> null
    }
}
