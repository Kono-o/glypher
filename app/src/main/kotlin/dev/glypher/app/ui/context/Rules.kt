package dev.glypher.app.ui.context

import dev.glypher.app.ui.press
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.CustomEvent
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.TriggerCatalog
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.studio.CommitSlider
import dev.glypher.app.ui.studio.Field
import dev.glypher.app.ui.studio.PillRow
import dev.glypher.app.ui.studio.ToggleLine
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.AllOf
import dev.glypher.core.model.BatteryBetween
import dev.glypher.core.model.Condition
import dev.glypher.core.model.ContextIs
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DaysOfWeek
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule
import dev.glypher.core.model.TimeWindow
import dev.glypher.core.model.lasts
import dev.glypher.core.render.StampIcons
import dev.glypher.engine.GlypherRuntime
import kotlin.math.roundToInt

/** Step one of a new rule: what starts it. Choosing creates the rule and opens it to pick its glyph. */
@Composable
fun NewRuleScreen(runtime: GlypherRuntime, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    Page("New rule", nav::back) {
        item("intro") {
            Text("What should start it?", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted)
        }
        TriggerCatalog.shelves.forEach { shelf ->
            item(shelf) {
                SectionHeader(shelf)
                Group(
                    TriggerCatalog.kinds.filter { it.shelf == shelf }.map { kind ->
                        { shape: Shape ->
                            NavRow(shape, kind.title, kind.blurb, leading = { StampIcons.icons.firstOrNull { it.name == kind.icon }?.let { MatrixView(it.frame, Modifier.size(44.dp)) } }) {
                                val profile = active.profile ?: return@NavRow
                                val rule = CustomEvent.create(kind)
                                // The user's own rules are the more specific ones, so they go on top.
                                active.save(profile.copy(rules = listOf(rule) + profile.rules))
                                nav.replace("context/${rule.id}")
                            }
                        }
                    },
                )
            }
        }
    }
}

private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/** States a rule can insist on, or rule out. */
private val STATES = listOf(
    "Charging" to ContextKey.CHARGING, "Locked" to ContextKey.LOCKED, "Screen on" to ContextKey.SCREEN_ON, "Face down" to ContextKey.FACE_DOWN,
    "Earphones in" to ContextKey.HEADPHONES, "Music playing" to ContextKey.MEDIA_PLAYING, "Do Not Disturb" to ContextKey.DO_NOT_DISTURB, "On a call" to ContextKey.CALL_ACTIVE, "Navigating" to ContextKey.NAVIGATING,
)

private fun clock(minute: Int) = "%02d:%02d".format(minute / 60 % 24, minute % 60)

/** When the rule applies, how long it shows, and how it sits with other glyphs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RulePanel(rule: Rule, custom: Boolean, update: ((Rule) -> Rule) -> Unit, onDelete: () -> Unit) {
    val parts: List<Condition> = when (val c = rule.conditions) { null -> emptyList(); is AllOf -> c.conditions; else -> listOf(c) }
    fun set(next: List<Condition>) = update { it.copy(conditions = if (next.isEmpty()) null else AllOf(next)) }
    fun swap(old: Condition?, new: Condition?) = set(parts.filterNot { it == old } + listOfNotNull(new))

    if (custom) {
        SectionHeader("Name")
        Column(Modifier.padding(horizontal = 16.dp)) { Card {
            // Typed text is kept here; saving goes through the database and would lag behind the keyboard.
            var name by remember(rule.id) { mutableStateOf(rule.name) }
            Field("Rule name", name) { v -> name = v; if (v.isNotBlank()) update { it.copy(name = v.trim()) } }
        } }
    }
    val trigger = rule.trigger
    if (trigger is OnEvent && trigger.event in setOf(EventKey.SHAKE_SIDEWAYS, EventKey.SHAKE_UP_DOWN, EventKey.FLIPPED_FACE_DOWN, EventKey.FLIPPED_FACE_UP)) Text(
        "Motion only reaches Glypher while the phone is awake. Glypher never keeps it awake, so a gesture may be missed after it has been lying still with the screen off.",
        Modifier.padding(horizontal = 24.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
    )

    RuleGameRow(rule, update)

    SectionHeader("Only if")
    Column(Modifier.padding(horizontal = 16.dp)) {
        Card {
            val window = parts.filterIsInstance<TimeWindow>().firstOrNull()
            ToggleLine("At certain hours", window?.let { "${clock(it.startMinute)} to ${clock(it.endMinute)}${if (it.endMinute < it.startMinute) " the next day" else ""}" }, window != null) { on -> swap(window, if (on) TimeWindow(22 * 60, 7 * 60) else null) }
            if (window != null) {
                CommitSlider("From", window.startMinute.toFloat(), 0f..1_425f, { clock(it.roundToInt() / 15 * 15) }) { v -> swap(window, window.copy(startMinute = v.roundToInt() / 15 * 15)) }
                CommitSlider("Until", window.endMinute.toFloat(), 0f..1_425f, { clock(it.roundToInt() / 15 * 15) }) { v -> swap(window, window.copy(endMinute = v.roundToInt() / 15 * 15)) }
            }
            val days = parts.filterIsInstance<DaysOfWeek>().firstOrNull()
            ToggleLine("On certain days", null, days != null) { on -> swap(days, if (on) DaysOfWeek(setOf(1, 2, 3, 4, 5)) else null) }
            if (days != null) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DAYS.forEachIndexed { i, d ->
                    val day = i + 1
                    val on = day in days.days
                    Box(
                        Modifier.weight(1f).aspectRatio(1f)
                            .press(CircleShape, if (on) GlypherColors.White else GlypherColors.Outline, role = Role.Checkbox) { swap(days, DaysOfWeek(if (on) days.days - day else days.days + day)) }
                            .semantics { contentDescription = d; selected = on },
                        contentAlignment = Alignment.Center,
                    ) { Text(d.take(1), style = MaterialTheme.typography.bodyLarge, color = if (on) GlypherColors.Black else GlypherColors.White) }
                }
            }
            val battery = parts.filterIsInstance<BatteryBetween>().firstOrNull()
            ToggleLine("At a battery level", null, battery != null) { on -> swap(battery, if (on) BatteryBetween(0, 50) else null) }
            if (battery != null) {
                CommitSlider("At least", battery.min.toFloat(), 0f..100f, { "${it.roundToInt()}%" }) { v -> swap(battery, battery.copy(min = v.roundToInt(), max = maxOf(battery.max, v.roundToInt()))) }
                CommitSlider("At most", battery.max.toFloat(), 0f..100f, { "${it.roundToInt()}%" }) { v -> swap(battery, battery.copy(max = v.roundToInt(), min = minOf(battery.min, v.roundToInt()))) }
            }
            Text("While the phone is…", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            Text("Tap once to require it, twice to rule it out.", style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                STATES.forEach { (label, key) ->
                    val state = parts.filterIsInstance<ContextIs>().firstOrNull { it.context == key }
                    Pill(if (state?.active == false) "Not ${label.lowercase()}" else label, selected = state != null, fill = GlypherColors.Outline) {
                        val rest = parts.filterNot { it is ContextIs && it.context == key }
                        set(when (state?.active) { null -> rest + ContextIs(key); true -> rest + ContextIs(key, active = false); false -> rest })
                    }
                }
            }
        }
    }

    SectionHeader("How it shows")
    Column(Modifier.padding(horizontal = 16.dp)) {
        Card {
            if (!trigger.lasts) {
                Text("Play for", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(
                    listOfNotNull(
                        "Once" to DurationPolicy.Loops(1), "Twice" to DurationPolicy.Loops(2), "3 times" to DurationPolicy.Loops(3),
                        "5 s" to DurationPolicy.ForMillis(5_000), "15 s" to DurationPolicy.ForMillis(15_000), "1 min" to DurationPolicy.ForMillis(60_000),
                        ("Until dismissed" to DurationPolicy.UntilDismissed).takeIf { trigger == OnEvent(EventKey.NOTIFICATION) },
                    ),
                    rule.action.duration,
                ) { d -> update { it.copy(action = it.action.copy(duration = d)) } }
                CommitSlider("Then rest for", rule.action.cooldownMs / 1000f, 0f..60f, { if (it < 0.5f) "no rest" else "${it.roundToInt()} s" }) { v -> update { it.copy(action = it.action.copy(cooldownMs = v.roundToInt() * 1_000L)) } }
            }
            Text("With other glyphs", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            PillRow(listOf("Transition in" to DisplayMode.TAKEOVER, "Play on top" to DisplayMode.OVERLAY), rule.action.mode) { m -> update { it.copy(action = it.action.copy(mode = m)) } }
            Text(
                if (rule.action.mode == DisplayMode.OVERLAY) "Drawn over whatever is showing, which keeps playing underneath. Intros and outros are skipped." else "Transitions from what is showing into this, then hands back.",
                style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted,
            )
        }
        if (custom) Pill("Delete rule", Modifier.padding(top = 14.dp), onClick = onDelete)
    }
}
