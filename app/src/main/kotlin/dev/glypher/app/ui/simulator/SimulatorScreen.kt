package dev.glypher.app.ui.simulator

import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.Transitions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.WhileContext
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.GlypherRuntime

/** Sample values so text in the looks has something to show while simulating. */
private val SAMPLES: Map<ContextKey, Map<String, String>> = mapOf(
    ContextKey.CALL_RINGING to mapOf("call.name" to "Sam"),
    ContextKey.LIVE_PROGRESS to mapOf("progress.percent" to "60"),
    ContextKey.MEDIA_PLAYING to mapOf("media.title" to "Sample song", "media.artist" to "Glypher"),
    ContextKey.BLUETOOTH_PAIRING to mapOf("bluetooth.name" to "Ear (3)"),
)

/** Every "while" moment, in the order Home lists them. */
private val WHILE_MOMENTS = GlyphContext.entries.mapNotNull { c -> (c.trigger as? WhileContext)?.let { c to it.context } }

/** Every "when" moment (one-shots), each a button that fires its event once. */
private val EVENT_MOMENTS = GlyphContext.entries.mapNotNull { c ->
    (c.trigger as? OnEvent)?.takeIf { c != GlyphContext.NOTIFICATIONS }?.let { c to it.event }
}

/** Pretend any moment is happening, and watch what Glypher shows (and why). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimulatorScreen(runtime: GlypherRuntime, nav: Navigator) {
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())

    Page(title = "Simulator", onBack = nav::back) {
        item(key = "preview") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixView(director.frame, Modifier.size(220.dp), "Live matrix")
                val p = director.presentation
                val base = director.decision?.base
                Text(
                    (p.sceneId ?: base?.sceneId)?.let { id -> scenes.firstOrNull { it.id == id }?.name } ?: "Nothing to show",
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlypherColors.White,
                    modifier = Modifier.padding(top = 18.dp),
                )
                val why = when {
                    p.transition != null -> "${Transitions.label(p.transition!!)} in progress"
                    p.phase == Presenter.Phase.ENTER -> "Intro, then the loop"
                    p.phase == Presenter.Phase.EXIT -> "Outro, then back to what's next"
                    base?.ruleId == null -> "Idle look"
                    else -> "Because a rule is active"
                }
                Text(why, style = DotStyle, color = GlypherColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item(key = "switches") {
            SectionHeader("Pretend that…")
            Group(
                WHILE_MOMENTS.map { (moment, key) ->
                    { shape: Shape ->
                        ToggleRow(shape, moment.title, null, overrides[key] == true) { on ->
                            if (on) runtime.hub.simulate(key, true, SAMPLES[key].orEmpty()) else runtime.hub.simulate(key, null)
                        }
                    }
                },
            )
        }
        item(key = "events") {
            SectionHeader("Make it happen once")
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EVENT_MOMENTS.forEach { (moment, event) ->
                    Pill(moment.title) { runtime.hub.emitNow { ContextEvent(event, it, sourcePackage = "simulator") } }
                }
            }
            Text(
                "Moments you've switched off on Home won't play. Some have a short cooldown so they don't repeat back to back.",
                style = MaterialTheme.typography.bodyMedium,
                color = GlypherColors.Muted,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
        }
        item(key = "actions") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Ping a notification", primary = true) {
                    runtime.hub.emitNow { ContextEvent(EventKey.NOTIFICATION, it, sourcePackage = "simulator") }
                }
                Pill("Reset") { runtime.hub.clearSimulation() }
            }
            Text(
                "These switches override the phone's real state until you turn them off or reset.",
                style = MaterialTheme.typography.bodyMedium,
                color = GlypherColors.Muted,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}
