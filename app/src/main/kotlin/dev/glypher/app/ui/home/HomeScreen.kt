package dev.glypher.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.*
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.Transitions
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(runtime: GlypherRuntime, nav: Navigator) {
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()
    val scenes = LocalScenes.current
    val active = rememberActiveProfile(runtime)
    val profile = active.profile


    val sceneById = scenes.associateBy { it.id }

    Page(
        title = "Glypher",
        onBack = null,
        actions = {
            Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Enable Glypher" }) {
                NothingSwitch(settings.enabled, { on -> scope.launch { runtime.settings.update { it.copy(enabled = on) } } })
            }
        },
    ) {
        item(key = "hero") {
            Column(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(GlypherColors.Card, RoundedCornerShape(32.dp))
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val live = settings.enabled && toyBound && director.outputAllowed
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LiveBadge(live, when {
                        !settings.enabled -> "Off"
                        overrides.isNotEmpty() -> "Simulating"
                        live -> "Live"
                        else -> "Preview"
                    })
                    Spacer(Modifier.weight(1f))
                    Text("GLYPH MATRIX", Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
                }
                Box(
                    Modifier.fillMaxWidth().height(234.dp).drawBehind {
                        val step = 9.dp.toPx()
                        val r = 112.dp.toPx()
                        for (i in 1..(size.width / step / 2).toInt()) for (j in -11..11) {
                            val offset = Offset(i * step, j * step)
                            if (offset.getDistance() > r + step && offset.x < center.x - 14.dp.toPx()) {
                                drawCircle(GlypherColors.Outline, 0.9.dp.toPx(), center + offset)
                                drawCircle(GlypherColors.Outline, 0.9.dp.toPx(), center - offset)
                            }
                        }
                        drawCircle(GlypherColors.Black, r)
                        drawCircle(GlypherColors.Outline, r, style = Stroke(1.dp.toPx()))
                        repeat(60) { i ->
                            val a = i * Math.PI / 30
                            val unit = Offset(kotlin.math.sin(a).toFloat(), -kotlin.math.cos(a).toFloat())
                            drawLine(if (i == 0) GlypherColors.Red else if (i % 5 == 0) GlypherColors.Muted else GlypherColors.Outline,
                                center + unit * (r - 5.dp.toPx()), center + unit * (r - (if (i % 5 == 0) 12 else 8).dp.toPx()),
                                (if (i == 0) 2 else 1).dp.toPx())
                        }
                    }, contentAlignment = Alignment.Center,
                ) { MatrixView(director.frame, Modifier.size(196.dp), "Current Glyph Matrix") }
                val p = director.presentation
                val showing = (p.sceneId ?: director.decision?.base?.sceneId)?.let { sceneById[it]?.name }
                // State-machine readout in the dot-matrix face: MOMENT · STAGE, or the hand-over under way.
                val moment = when (p.key) {
                    null -> null
                    "idle" -> GlyphContext.CLOCK.title
                    else -> GlyphContext.entries.firstOrNull { it.ruleId == p.key }?.title
                        ?: profile?.rules?.firstOrNull { it.id == p.key }?.name
                }
                val stage = when (p.phase) {
                    Presenter.Phase.ENTER -> "Intro"
                    Presenter.Phase.EXIT -> "Outro"
                    else -> null
                }
                val readout = listOfNotNull(moment, stage, p.transition?.let { Transitions.label(it) }).joinToString("  ·  ")
                Text(
                    readout.uppercase().ifBlank { " " },
                    style = MaterialTheme.typography.labelMedium,
                    color = GlypherColors.Muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    when {
                        !settings.enabled -> "Glypher is off"
                        profile == null || scenes.isEmpty() -> "Loading looks…"
                        showing == null -> "No active look"
                        else -> showing
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlypherColors.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(Modifier.padding(top = 16.dp).fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (toyBound) "Settings" else "Set up Glyph", Modifier.weight(1f), primary = true) { nav.tab(Routes.SETTINGS) }
                    Pill("Simulator", Modifier.weight(1f), fill = GlypherColors.Outline) {
                        nav.go(Routes.SIMULATOR)
                    }
                }
            }
        }
        item("flow") {
            Group(listOf { shape -> NavRow(shape, "Flow", "How one look leads to the next") { nav.go(Routes.FLOW) } }, Modifier.padding(top = 8.dp))
        }
        item("shortcuts") {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Everyday", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.press(RoundedCornerShape(24.dp), GlypherColors.Black) { nav.tab(Routes.MOMENTS) }
                    .heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("All moments", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                    ChevronIcon()
                }
            }
        }
        GlyphContext.entries.filter { it.group == MomentGroup.EVERYDAY }.chunked(2).forEach { pair ->
            item(pair.first().name) {
                val t = rememberPreviewTime()
                val ctx = rememberPreviewContext(runtime)
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { c ->
                        val scene = sceneById[profile?.let(c::sceneId)]
                        val on = profile?.let(c::isOn) == true
                        Column(Modifier.weight(1f).press(RoundedCornerShape(24.dp), GlypherColors.Card) { nav.go(Routes.context(c)) }.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ScenePreview(scene, t, ctx, 56.dp)
                                Spacer(Modifier.weight(1f))
                                ChevronIcon()
                            }
                            Text(c.title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                            Text(if (on) scene?.name ?: "Choose look" else "Off", color = GlypherColors.Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
