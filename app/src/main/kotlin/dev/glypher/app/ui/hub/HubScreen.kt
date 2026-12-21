package dev.glypher.app.ui.hub

import dev.glypher.app.ui.ChoiceRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import dev.glypher.app.ui.TransitionPicker
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.BuildConfig
import dev.glypher.app.ui.EffectPicker
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.data.ClockFormat
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

@Composable
fun HubScreen(runtime: GlypherRuntime, nav: Navigator) {
    val scope = rememberCoroutineScope()
    val s by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val link by runtime.driver.state.collectAsStateWithLifecycle()
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()
    fun update(f: (GlypherSettings) -> GlypherSettings) = scope.launch { runtime.settings.update(f) }

    Page(title = "Hub", onBack = null) {
        item("setup") { dev.glypher.app.ui.setup.SetupSection(runtime) }
        item("lights") {
            val lights = rememberLights()
            val on = lights.values.count { it == NothingLight.State.ON }
            val check = lights.values.count { it == NothingLight.State.UNKNOWN }
            SectionHeader("Nothing's lights")
            Group(listOf { shape: Shape ->
                NavRow(
                    shape, if (on > 0) "$on can play over Glypher" else if (check > 0) "$check to check yourself" else "None in the way",
                    if (on > 0) lights.filterValues { it == NothingLight.State.ON }.keys.joinToString { it.title } + ". See how to switch them off" else "The phone's own ringtone, notification and charging lights",
                ) { nav.go(Routes.LIGHTS) }
            })
        }
        item("files") {
            val v by runtime.vault.state.collectAsStateWithLifecycle()
            SectionHeader("Your glyphs")
            Group(listOf { shape: Shape ->
                NavRow(shape, if (v.glyphs == 0) "Import, bring back" else if (v.glyphs == 1) "1 glyph" else "${v.glyphs} glyphs", v.problem ?: if (v.glyphs == 0) "Add .glypher files, or glyphs from an earlier install" else "Saved in ${v.folder}. Import, export, delete") { nav.go(Routes.FILES) }
            })
        }
        item(key = "output") {
            SectionHeader("Matrix")
            Group(
                listOf(
                    { shape: Shape ->
                        SliderRow(shape, "Brightness", "${(s.brightness * 100).toInt()}%", s.brightness, 0.05f..1f) { v -> update { it.copy(brightness = v) } }
                    },
                    { shape: Shape ->
                        SliderRow(shape, "Smoothness", "${s.maxFps} fps", s.maxFps.toFloat(), 1f..60f) { v -> update { it.copy(maxFps = v.toInt()) } }
                    },
                    { shape: Shape ->
                        SliderRow(
                            shape, "Refresh interval", if (s.reassertMs == 0) "off" else "every ${s.reassertMs / 1000.0}s", s.reassertMs.toFloat(), 0f..10_000f,
                            hint = "Re-sends the picture after Nothing's own lights may have covered it",
                        ) { v -> update { it.copy(reassertMs = (v / 500).toInt() * 500) } }
                    },
                ),
            )
        }
        item(key = "clock") {
            SectionHeader("Clock")
            Group(
                listOf { shape: Shape ->
                    ChoiceRow(shape, "Time format", listOf("12-hour" to ClockFormat.H12, "24-hour" to ClockFormat.H24, "Auto" to ClockFormat.SYSTEM), s.clockFormat) { f -> update { it.copy(clockFormat = f) } }
                },
            )
        }
        item(key = "transitions") {
            val t = rememberPreviewTime()
            val ctx = rememberPreviewContext(runtime)
            SectionHeader("Transitions")
            Text(
                "How one glyph hands over to the next, e.g. from the clock to charging. Each event can pick its own.",
                style = MaterialTheme.typography.bodyMedium,
                color = GlypherColors.Muted,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )
            TransitionPicker(s.transition, t, ctx, s.transitionMs.toLong(), includeDefault = false, defaultKind = s.transition) { kind ->
                update { it.copy(transition = kind) }
            }
            Spacer(Modifier.height(10.dp))
            Group(
                listOf { shape: Shape ->
                    SliderRow(shape, "Duration", "%.2fs".format(s.transitionMs / 1000f), s.transitionMs.toFloat(), 150f..1_500f) { v ->
                        update { it.copy(transitionMs = (v / 50).toInt() * 50) }
                    }
                },
            )
        }
        item(key = "effects") {
            SectionHeader("Effects")
            Text(
                "A finishing touch laid over every glyph. Each event can have its own, or none.",
                style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            )
            EffectPicker(s.effect, rememberPreviewTime(), rememberPreviewContext(runtime)) { e -> update { it.copy(effect = e) } }
        }
        item(key = "toys") {
            SectionHeader("Toys")
            Group(listOf { shape: Shape -> dev.glypher.app.ui.ToggleRow(shape, "Vibration", "Feel the dice land and the compass tick", s.toyHaptics) { on -> update { it.copy(toyHaptics = on) } } })
        }
        item(key = "connect") {
            SectionHeader("Connected apps")
            val apps by runtime.packs.apps.collectAsStateWithLifecycle()
            Group(listOf { shape: Shape ->
                val on = apps.values.count { !it.isProject && it.isOn }
                NavRow(shape, "Apps and projects", if (on == 0) "Let other apps light the matrix, or make a pack for yours" else "$on ${if (on == 1) "app" else "apps"} connected") { nav.go(Routes.CONNECT) }
            })
        }
        item(key = "updates") {
            SectionHeader("Updates")
            Group(listOf { shape: Shape -> NavRow(shape, "Glypher ${BuildConfig.VERSION_NAME}", if (s.autoUpdate) "Checks GitHub for updates" else "Automatic checks are off", leading = { GitHubIcon() }) { nav.go(Routes.UPDATE) } })
        }
        item(key = "diag") {
            SectionHeader("Diagnostics")
            Group(
                listOf(
                    "Link" to "${link.status} ${link.detail}".trim(),
                    "Toy" to if (toyBound) "bound (live)" else "not the active toy",
                    "Output" to if (director.outputAllowed) "to the matrix" else "preview only",
                    "Frames sent" to link.framesSent.toString(),
                    "Last error" to (link.lastError ?: "none"),
                    "Engine" to if (director.running) "running" else "stopped",
                    "Next wake" to (director.nextWakeInMs?.let { "$it ms" } ?: "on next change"),
                ).map { (k, v) -> { shape: Shape -> DataRow(shape, k, v) } },
            )
        }
        item(key = "about") {
            SectionHeader("About")
            About()
        }
    }
}

@Composable
private fun SliderRow(
    shape: Shape, title: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, hint: String? = null,
    onChange: (Float) -> Unit,
) {
    RowSurface(shape, onClick = null, minHeight = 96.dp) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = GlypherColors.White, modifier = Modifier.weight(1f))
                Text(value, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted)
            }
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            Slider(
                value = current, onValueChange = onChange, valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = GlypherColors.White, activeTrackColor = GlypherColors.White,
                    inactiveTrackColor = GlypherColors.Outline,
                ),
            )
        }
    }
}

@Composable
private fun DataRow(shape: Shape, label: String, value: String) {
    RowSurface(shape, onClick = null, minHeight = 56.dp) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.labelMedium, color = GlypherColors.White, modifier = Modifier.weight(0.6f))
    }
}
