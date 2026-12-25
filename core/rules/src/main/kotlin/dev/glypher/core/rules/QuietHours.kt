package dev.glypher.core.rules

/** A daily stretch of time, in minutes after midnight. It may run over midnight. */
data class QuietHours(val from: Int, val to: Int) {
    fun covers(minute: Int): Boolean = when {
        from == to -> false
        from < to -> minute in from until to
        else -> minute >= from || minute < to
    }

    /** Minutes from [minute] until [covers] next changes; null when it never does. */
    fun minutesUntilChange(minute: Int): Int? {
        if (from == to) return null
        fun until(edge: Int) = Math.floorMod(edge - minute, DAY).let { if (it == 0) DAY else it }
        return until(if (covers(minute)) to else from)
    }

    companion object {
        const val DAY = 24 * 60
    }
}
