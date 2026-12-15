package dev.glypher.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A profile is an ordered rule list plus an idle scene. Order is priority: index 0 wins.
 * Exactly one profile is active at a time.
 */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    /** Shown when no takeover rule is active. Null = matrix off when idle. */
    val idleSceneId: String?,
    val rules: List<Rule> = emptyList(),
)

/**
 * "When [trigger] (and [conditions]) show [action].sceneId."
 * See docs/ARCHITECTURE.md "Rule engine" for exact semantics.
 */
@Serializable
data class Rule(
    val id: String,
    val name: String,
    val trigger: Trigger,
    val action: RuleAction,
    val conditions: Condition? = null,
    val enabled: Boolean = true,
)

@Serializable
sealed interface Trigger

/** Level trigger: the rule is active while the context is active. */
@Serializable
@SerialName("while")
data class WhileContext(val context: ContextKey) : Trigger

/** Edge trigger: each matching event starts (or restarts) an activation. */
@Serializable
@SerialName("on")
data class OnEvent(val event: EventKey) : Trigger

/** Always active (subject to conditions), e.g. "between 23:00 and 07:00 show the night clock". */
@Serializable
@SerialName("always")
data object Always : Trigger

/** Continuous states the engine tracks. */
@Serializable
enum class ContextKey {
    SCREEN_ON,
    SCREEN_OFF,
    LOCKED,
    CHARGING,
    CHARGING_FAST,
    BATTERY_FULL,
    BATTERY_LOW,
    CALL_RINGING,
    CALL_ACTIVE,
    CAMERA_IN_USE,
    TORCH_ON,
    MEDIA_PLAYING,
    LIVE_PROGRESS,
    DO_NOT_DISTURB,
    HEADPHONES,
    FACE_DOWN,
    TIMER_RUNNING,
    /** Set and cleared through the integration API; the name is in Condition/variables. */
    CUSTOM,
    /** Something is looking for Bluetooth devices (e.g. the pairing screen is open). */
    BLUETOOTH_SCANNING,
    /** A Bluetooth device is being paired. */
    BLUETOOTH_PAIRING,
    /** Wi-Fi is joining a network (authenticating, getting an address). */
    WIFI_CONNECTING,
    /** An alarm is going off (the clock app's full-screen alarm notification). */
    ALARM_RINGING,
    /** Turn-by-turn navigation is running. */
    NAVIGATING,
    /** Some app is recording from the microphone. */
    MIC_IN_USE,
}

/** Instantaneous happenings. */
@Serializable
enum class EventKey {
    NOTIFICATION,
    CALL_MISSED,
    CALL_ENDED,
    VOLUME_CHANGED,
    CHARGER_CONNECTED,
    CHARGER_DISCONNECTED,
    UNLOCKED,
    TIMER_FINISHED,
    CUSTOM,
    BLUETOOTH_CONNECTED,
    BLUETOOTH_DISCONNECTED,
    BLUETOOTH_PAIRED,
    BLUETOOTH_PAIR_FAILED,
    WIFI_CONNECTED,
    WIFI_FAILED,
    WIFI_DISCONNECTED,
    BATTERY_FULL,
    BATTERY_LOW,
    HEADPHONES_CONNECTED,
    HEADPHONES_DISCONNECTED,
    SILENT_ON,
    SILENT_OFF,
    DND_ON,
    DND_OFF,
    AIRPLANE_ON,
    AIRPLANE_OFF,
    /** A progress notification (download, delivery) reached the end. */
    PROGRESS_DONE,
}

@Serializable
sealed interface Condition

@Serializable
@SerialName("all")
data class AllOf(val conditions: List<Condition>) : Condition

@Serializable
@SerialName("any")
data class AnyOf(val conditions: List<Condition>) : Condition

@Serializable
@SerialName("not")
data class Not(val condition: Condition) : Condition

/** Local time window in minutes since midnight; may wrap past midnight (e.g. 1380..420). */
@Serializable
@SerialName("time")
data class TimeWindow(val startMinute: Int, val endMinute: Int) : Condition

/** ISO days, 1 = Monday .. 7 = Sunday. */
@Serializable
@SerialName("days")
data class DaysOfWeek(val days: Set<Int>) : Condition

@Serializable
@SerialName("battery")
data class BatteryBetween(val min: Int = 0, val max: Int = 100) : Condition

@Serializable
@SerialName("context")
data class ContextIs(val context: ContextKey, val active: Boolean = true) : Condition

/** Matches the source app of the triggering event (notifications, live progress). */
@Serializable
@SerialName("app")
data class FromApp(val packages: Set<String>) : Condition

/** Matches an event or snapshot attribute, e.g. key "custom.name" equals "washer". */
@Serializable
@SerialName("attr")
data class AttributeEquals(val key: String, val value: String) : Condition

@Serializable
data class RuleAction(
    val sceneId: String,
    val mode: DisplayMode = DisplayMode.TAKEOVER,
    val duration: DurationPolicy = DurationPolicy.WhileActive,
    /** Once shown, keep showing at least this long (anti-flicker). */
    val minDisplayMs: Long = 0,
    /** After an activation ends, ignore new events for this long. */
    val cooldownMs: Long = 0,
    /** How this rule's look arrives on screen. AUTO uses the app-wide setting. */
    val transition: Transition = Transition.AUTO,
    /**
     * Optional intro: played once when the rule takes over, before [sceneId] starts looping
     * (e.g. a plug sliding in before the charging ring).
     */
    val enterSceneId: String? = null,
    /**
     * Optional outro: played once after the rule stops (its context ended), before the next look
     * appears. Skipped when something more important interrupts.
     */
    val exitSceneId: String? = null,
)

@Serializable
enum class DisplayMode {
    /** Replaces everything with lower priority. */
    TAKEOVER,
    /** Drawn on top of the current takeover/idle scene. */
    OVERLAY,
}

@Serializable
sealed interface DurationPolicy {
    /** Level triggers: as long as the context is active. Edge triggers: falls back to 5 s. */
    @Serializable
    @SerialName("while_active")
    data object WhileActive : DurationPolicy

    @Serializable
    @SerialName("for")
    data class ForMillis(val millis: Long) : DurationPolicy

    /** Play the scene's cycle N times (needs Scene.cycleMs or a frames layer). */
    @Serializable
    @SerialName("loops")
    data class Loops(val count: Int) : DurationPolicy

    /** Until the triggering notification is removed or the user dismisses it in-app. */
    @Serializable
    @SerialName("until_dismissed")
    data object UntilDismissed : DurationPolicy
}

/** How one look hands over to the next on the matrix. */
@Serializable
enum class Transition {
    /** Use the app-wide default (Settings). */
    AUTO,
    /** Instant switch. */
    CUT,
    /** Cross-fade. */
    FADE,
    /** Old look fades out completely before the new one fades in. */
    DIP,
    /** LEDs flip over one by one in a fixed random order, like a dot-matrix refresh. */
    DISSOLVE,
    /** A line sweeps from top to bottom. */
    WIPE_DOWN,
    /** A line sweeps from bottom to top. */
    WIPE_UP,
    /** A clock hand sweeps round clockwise from 12. */
    SWEEP,
    /** A circle opens from the centre. */
    IRIS,
    /** The old look slides up and away as the new one rises in. */
    PUSH_UP,
}
