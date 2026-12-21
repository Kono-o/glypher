package dev.glypher.core.rules

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey

/**
 * Everything the engine knows about the phone at one instant. Produced by the context sources in
 * `:engine`, consumed by [RuleEngine] and by the renderer (via [values] for `{variables}`).
 */
data class ContextSnapshot(
    val active: Set<ContextKey> = emptySet(),
    /** Battery percentage 0..100, null when unknown. */
    val batteryLevel: Int? = null,
    /** Local wall-clock minute of day 0..1439. */
    val minuteOfDay: Int = 0,
    /** ISO day of week, 1 = Monday .. 7 = Sunday. */
    val dayOfWeek: Int = 1,
    /** Free-form values for templates and attribute conditions, e.g. "media.title", "custom.washer". */
    val values: Map<String, String> = emptyMap(),
    /** What connected apps say is going on, as `AppIds.state`. */
    val apps: Set<String> = emptySet(),
) {
    fun isActive(key: ContextKey): Boolean = key in active
}

/** Something that happened, e.g. a notification was posted. */
data class ContextEvent(
    val key: EventKey,
    /** Monotonic time in ms (same clock as the engine's `now`). */
    val at: Long,
    /** Source package for app-originated events, if known. */
    val sourcePackage: String? = null,
    /** Identifies the thing that can later be dismissed, e.g. a notification key. */
    val dismissKey: String? = null,
    val attributes: Map<String, String> = emptyMap(),
) {
    companion object {
        /** Attribute naming who it is from. Held in memory only while the moment lasts; never stored or logged. */
        const val PERSON = "person"
        /** Which of a connected app's moments it was ([EventKey.CUSTOM]). */
        const val MOMENT = "moment"
        /** The group or channel it was written in. In memory only, like [PERSON]. */
        const val CHAT = "chat"
        /** The notification's title, for apps that don't say who wrote. Dropped once rules have been checked. */
        const val TITLE = "title"
        /** What it says. Only filled in when a rule looks for words, and dropped once rules have been checked. */
        const val TEXT = "text"
    }
}
