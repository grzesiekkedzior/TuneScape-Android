package io.github.grzesiekkedzior.tunescape.data.updates

internal data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
    override fun toString() = "$major.$minor.$patch"
}

private val stable = Regex("v?(0|[1-9][0-9]{0,9})\\.(0|[1-9][0-9]{0,9})\\.(0|[1-9][0-9]{0,9})")

internal fun version(value: String): Version? {
    val match = stable.matchEntire(value) ?: return null
    val (major, minor, patch) = match.destructured
    return Version(major.toIntOrNull() ?: return null, minor.toIntOrNull() ?: return null, patch.toIntOrNull() ?: return null)
}
