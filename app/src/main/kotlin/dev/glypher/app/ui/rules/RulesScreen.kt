package dev.glypher.app.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.SectionLabel
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.Always
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.Scene
import dev.glypher.core.model.WhileContext
import dev.glypher.core.rules.RuleStatus
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

/**
 * M0 rules screen: the active profile's rules as sentences, in priority order, with on/off,
 * move up/down, and live status from the engine ("why is this showing?").
 * The sentence editor, conditions and profiles UI are milestone M4.
 */
@Composable
fun RulesScreen(runtime: GlypherRuntime, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val profiles by runtime.library.profiles.collectAsStateWithLifecycle(emptyList())
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()

    fun save(updated: Profile) = scope.launch {
        runtime.library.saveProfile(updated, profiles.indexOfFirst { it.id == updated.id }.coerceAtLeast(0))
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("RULES", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 24.dp))
        if (profile == null) {
            Text("Loading…", color = GlypherColors.Muted)
            return@Column
        }
        Text("Profile: ${profile.name} · idle: ${scenes.nameOf(profile.idleSceneId) ?: "off"}", color = GlypherColors.Muted)
        SectionLabel("Top wins")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(profile.rules, key = { _, r -> r.id }) { index, rule ->
                val trace = director.trace.firstOrNull { it.ruleId == rule.id }
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.titleMedium)
                            Text(sentence(rule, scenes), style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
                        }
                        Switch(checked = rule.enabled, onCheckedChange = { on ->
                            save(profile.copy(rules = profile.rules.map { if (it.id == rule.id) it.copy(enabled = on) else it }))
                        })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text(
                            statusLabel(trace?.status) + (trace?.reason?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (trace?.status == RuleStatus.SHOWING) GlypherColors.Red else GlypherColors.Muted,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { save(profile.copy(rules = profile.rules.move(index, index - 1))) }, enabled = index > 0) { Text("▲") }
                        IconButton(onClick = { save(profile.copy(rules = profile.rules.move(index, index + 1))) }, enabled = index < profile.rules.lastIndex) { Text("▼") }
                    }
                }
            }
        }
    }
}

private fun List<Scene>.nameOf(id: String?) = id?.let { sid -> firstOrNull { it.id == sid }?.name ?: sid }

private fun sentence(rule: Rule, scenes: List<Scene>): String {
    val scene = scenes.nameOf(rule.action.sceneId)
    val trigger = when (val t = rule.trigger) {
        is WhileContext -> "While ${t.context.name.lowercase().replace('_', ' ')}"
        is OnEvent -> "On ${t.event.name.lowercase().replace('_', ' ')}"
        Always -> "Always"
    }
    val mode = if (rule.action.mode == DisplayMode.OVERLAY) " on top" else ""
    val duration = when (val d = rule.action.duration) {
        DurationPolicy.WhileActive -> ""
        is DurationPolicy.ForMillis -> " for ${d.millis / 1000.0}s"
        is DurationPolicy.Loops -> " × ${d.count}"
        DurationPolicy.UntilDismissed -> " until dismissed"
    }
    val conditions = if (rule.conditions != null) " (with conditions)" else ""
    return "$trigger, show $scene$mode$duration$conditions"
}

private fun statusLabel(s: RuleStatus?) = when (s) {
    RuleStatus.SHOWING -> "SHOWING"
    RuleStatus.ACTIVE_HIDDEN -> "ACTIVE, HIDDEN"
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
