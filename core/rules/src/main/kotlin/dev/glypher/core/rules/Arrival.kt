package dev.glypher.core.rules

/**
 * "Arriving in 12 mins" as a progress bar, for deliveries and rides whose notification has no bar of
 * its own. The first (or longest) wait seen counts as the whole way. Nothing but numbers is kept.
 */
class Arrival {
    private var key: String? = null
    private var longest = 0

    /** Percent of the way for the notification [key], now [minutes] from done. */
    fun percent(key: String, minutes: Int): Int {
        if (key != this.key) { this.key = key; longest = minutes }
        longest = maxOf(longest, minutes, 1)
        return ((longest - minutes) * 100 / longest).coerceIn(4, 100)
    }

    companion object {
        private val TIME = Regex("(?:(\\d{1,2})\\s*(?:h|hr|hrs|hour|hours)\\b\\s*(?:and\\s*)?)?(\\d{1,3})(?:\\s*[-–]\\s*\\d{1,3})?\\s*(?:min|mins|minute|minutes)\\b(?!\\s*(?:ago|late))", RegexOption.IGNORE_CASE)

        /** The minutes left that [text] speaks of, if any. */
        fun minutes(text: String): Int? = TIME.find(text)?.let { m -> (m.groupValues[1].toIntOrNull() ?: 0) * 60 + m.groupValues[2].toInt() }

        /** Apps known to say it in words, in an ongoing notification. */
        val APPS = setOf(
            "in.swiggy.android", "com.application.zomato", "com.grofers.customerapp", "com.zeptoconsumerapp",
            "com.ubercab", "com.ubercab.eats", "com.olacabs.customer", "com.rapido.passenger",
            "me.lyft.android", "com.dd.doordash", "com.deliveroo.orderapp", "ee.mtakso.client", "com.grabtaxi.passenger",
        )
    }
}
