package dev.glypher.app.update

/** A `major.minor.patch` version. Anything after a dash ("-dev") counts as older than the plain one. */
data class Version(val major: Int, val minor: Int, val patch: Int, val label: String = "") : Comparable<Version> {
    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }, { it.label.isEmpty() }, { it.label })

    override fun toString() = "$major.$minor.$patch" + if (label.isEmpty()) "" else "-$label"

    companion object {
        private val SHAPE = Regex("""v?(\d{1,4})\.(\d{1,4})\.(\d{1,4})(?:-([0-9A-Za-z.]+))?""")
        fun parse(text: String): Version? = SHAPE.matchEntire(text.trim())?.destructured?.let { (a, b, c, label) -> Version(a.toInt(), b.toInt(), c.toInt(), label) }
    }
}
