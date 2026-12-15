package dev.glypher.app.ui.rules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.ArrowIcon
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.Always
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule
import dev.glypher.core.model.Scene
import dev.glypher.core.model.WhileContext
import dev.glypher.core.rules.RuleStatus
import dev.glypher.engine.GlypherRuntime

/**
 * Priority: the active profile's rules top to bottom (top wins), each as a sentence, with live
 * status from the engine so "why is this showing?" is answered at a glance.
 */
@Composable
fun RulesScreen(runtime: GlypherRuntime, nav: Navigator) {
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val active = rememberActiveProfile(runtime)
    val profile = active.profile

    Page(title = "Priority", onBack = nav::back) {
        item(key = "intro") {
            Text(
                "When two moments happen at once, the higher one shows. Notifications play on top of whatever is showing.",
                style = MaterialTheme.typography.bodyLarge,
                color = GlypherColors.Muted,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
        if (profile == null) return@Page
        item(key = "rules") {
            SectionHeader("${profile.name} · idle: ${scenes.nameOf(profile.idleSceneId) ?: "off"}")
            Group(
                profile.rules.mapIndexed { index, rule ->
                    { shape: Shape ->
                        val trace = director.trace.firstOrNull { it.ruleId == rule.id }
                        RowSurface(shape, onClick = null, minHeight = 96.dp) {
                            Text("${index + 1}", style = DotStyle, color = GlypherColors.White, modifier = Modifier.widthIn(min = 30.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.titleMedium, color = if (rule.enabled) GlypherColors.White else GlypherColors.Faint)
                                Text(sentence(rule, scenes), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                                Text(
                                    statusLabel(trace?.status),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (trace?.status == RuleStatus.SHOWING) GlypherColors.Red else GlypherColors.Faint,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconTap("Move up", { active.save(profile.copy(rules = profile.rules.move(index, index - 1))) }) { ArrowIcon(up = true, enabled = index > 0) }
                                    IconTap("Move down", { active.save(profile.copy(rules = profile.rules.move(index, index + 1))) }) { ArrowIcon(up = false, enabled = index < profile.rules.lastIndex) }
                                }
                                NothingSwitch(rule.enabled, { on ->
                                    active.save(profile.copy(rules = profile.rules.map { if (it.id == rule.id) it.copy(enabled = on) else it }))
                                })
                            }
                            Spacer(Modifier.width(0.dp))
                        }
                    }
                },
            )
        }
    }
}

private fun List<Scene>.nameOf(id: String?) = id?.let { sid -> firstOrNull { it.id == sid }?.name ?: sid }

private fun sentence(rule: Rule, scenes: List<Scene>): String {
    val scene = scenes.nameOf(rule.action.sceneId)
    val trigger = when (val t = rule.trigger) {
        is WhileContext -> "While ${t.context.name.lowercase().replace('_', ' ')}"
        is OnEvent -> "On each ${t.event.name.lowercase().replace('_', ' ')}"
        Always -> "Always"
    }
    val mode = if (rule.action.mode == DisplayMode.OVERLAY) " on top" else ""
    val duration = when (val d = rule.action.duration) {
        DurationPolicy.WhileActive -> ""
        is DurationPolicy.ForMillis -> " for ${d.millis / 1000.0}s"
        is DurationPolicy.Loops -> " ×${d.count}"
        DurationPolicy.UntilDismissed -> " until dismissed"
    }
    return "$trigger, show $scene$mode$duration"
}

private fun statusLabel(s: RuleStatus?) = when (s) {
    RuleStatus.SHOWING -> "● SHOWING NOW"
    RuleStatus.ACTIVE_HIDDEN -> "ACTIVE, OUTRANKED"
    RuleStatus.INACTIVE -> "WAITING"
    RuleStatus.CONDITIONS_FALSE -> "CONDITIONS NOT MET"
    RuleStatus.COOLDOWN -> "COOLING DOWN"
    RuleStatus.DISABLED -> "OFF"
    null -> "—"
}

private fun <T> List<T>.move(from: Int, to: Int): List<T> {
    if (to !in indices) return this
    val m = toMutableList()
    m.add(to, m.removeAt(from))
    return m
}
