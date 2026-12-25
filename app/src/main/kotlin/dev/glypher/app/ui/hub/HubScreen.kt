package dev.glypher.app.ui.hub
import dev.glypher.app.ui.press
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.sp
import dev.glypher.app.ui.TransitionPreview
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.fillMaxSize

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
        item("setup") {
            val lights = rememberLights()
            val on = lights.values.count { it == NothingLight.State.ON }
            val check = lights.values.count { it == NothingLight.State.UNKNOWN }
            // Nothing's own lights are the last thing to set up: switch off what would play over Glypher.
            dev.glypher.app.ui.setup.SetupSection(runtime, listOf { shape: Shape ->
                NavRow(
                    shape, "Nothing's lights",
                    if (on > 0) lights.filterValues { it == NothingLight.State.ON }.keys.joinToString { it.title } + " can play over Glypher" else if (check > 0) "$check to check yourself" else "None in the way",
                    trailing = if (on == 0 && check == 0) "On" else null,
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
        item(key = "connect") {
            SectionHeader("Connected apps")
            val apps by runtime.packs.apps.collectAsStateWithLifecycle()
            Group(listOf { shape: Shape ->
                val on = apps.values.count { !it.isProject && it.isOn }
                val shown = apps.values.filter { !it.isProject }.take(4)
                NavRow(
                    shape, "Apps and projects", if (on == 0) "Let other apps light the matrix, or make a pack for yours" else "$on ${if (on == 1) "app" else "apps"} connected",
                    // The apps themselves, overlapping a little, in place of a generic icon.
                    leading = if (shown.isEmpty()) null else ({
                        Box(Modifier.width((22 + 16 * (shown.size - 1)).dp).height(34.dp)) {
                            shown.forEachIndexed { i, app ->
                                Box(Modifier.offset(x = (16 * i).dp).align(Alignment.CenterStart).size(26.dp).background(GlypherColors.Card, CircleShape).padding(2.dp)) {
                                    dev.glypher.app.ui.connect.AppIcon(app.owner, 22, app.pack.name)
                                }
                            }
                        }
                    }),
                ) { nav.go(Routes.CONNECT) }
            })
        }
        item(key = "icon") {
            SectionHeader("App icon")
            AppIconChoice()
        }
        item(key = "quiet") {
            SectionHeader("Quiet hours")
            QuietHoursRows(s, ::update)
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
                    "Output" to if (!director.outputAllowed) "preview only" else if (director.quiet) "quiet hours" else "to the matrix",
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


/** The look every glyph change and every glyph gets unless it picks its own: shown in Flow, under Style. */
@Composable
fun DefaultStyle(runtime: GlypherRuntime) {
    val scope = rememberCoroutineScope()
    val s by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    fun update(f: (GlypherSettings) -> GlypherSettings) = scope.launch { runtime.settings.update(f) }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val effect = s.effect
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 36.dp)) {
        item("preview") {
            // Everything below, playing at once: the clock handing over to charging and back, with the effect on top.
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(150.dp).background(GlypherColors.Card, CircleShape), contentAlignment = Alignment.Center) {
                    val glow = effect?.let { e -> dev.glypher.core.render.BuiltInPresets.clock.let { c -> c.copy(layers = c.layers.map { l -> l.copy(effects = l.effects + e) }) } }
                    TransitionPreview(s.transition, t, ctx, s.transitionMs.toLong(), 136.dp, glow ?: dev.glypher.core.render.BuiltInPresets.clock, dev.glypher.core.render.BuiltInPresets.charging)
                }
                Text(
                    dev.glypher.core.render.Transitions.label(s.transition) + " · " + "%.2fs".format(s.transitionMs / 1000f) + (effect?.let { " · " + it.kind.name.lowercase().replaceFirstChar(Char::uppercase) } ?: ""),
                    Modifier.padding(top = 10.dp), style = dev.glypher.app.ui.theme.DotStyle.copy(fontSize = 13.sp), color = GlypherColors.Muted,
                )
            }
        }
        item("transitions") {
            SectionHeader("Transition")
            TransitionPicker(s.transition, t, ctx, s.transitionMs.toLong(), includeDefault = false, defaultKind = s.transition) { kind -> update { it.copy(transition = kind) } }
            Spacer(Modifier.height(10.dp))
            Group(listOf { shape: Shape ->
                SliderRow(shape, "Duration", "%.2fs".format(s.transitionMs / 1000f), s.transitionMs.toFloat(), 150f..1_500f) { v -> update { it.copy(transitionMs = (v / 50).toInt() * 50) } }
            })
        }
        item("effects") {
            SectionHeader("Effect")
            EffectPicker(effect, t, ctx) { e -> update { it.copy(effect = e) } }
            if (effect != null) {
                Spacer(Modifier.height(10.dp))
                Group(listOf(
                    { shape: Shape -> SliderRow(shape, "Strength", "${(effect.amount * 100).toInt()}%", effect.amount, 0.05f..1f) { v -> update { it.copy(effect = effect.copy(amount = v)) } } },
                    { shape: Shape -> SliderRow(shape, "Speed", "%.1fs".format(effect.periodMs / 1000f), effect.periodMs.toFloat(), 200f..4_000f) { v -> update { it.copy(effect = effect.copy(periodMs = (v / 100).toInt() * 100)) } } },
                    { shape: Shape -> SliderRow(shape, "Size", "${(effect.size * 100).toInt()}%", effect.size, 0.1f..1f) { v -> update { it.copy(effect = effect.copy(size = v)) } } },
                ))
            }
        }
        item("motion") {
            SectionHeader("Motion")
            Group(listOf(
                { shape: Shape -> SliderRow(shape, "Smoothness", "${s.maxFps} fps", s.maxFps.toFloat(), 1f..60f) { v -> update { it.copy(maxFps = v.toInt()) } } },
                { shape: Shape ->
                    SliderRow(shape, "Refresh interval", if (s.reassertMs == 0) "off" else "every ${s.reassertMs / 1000.0}s", s.reassertMs.toFloat(), 0f..10_000f) { v -> update { it.copy(reassertMs = (v / 500).toInt() * 500) } }
                },
            ))
        }
        item("toys") {
            SectionHeader("Toys")
            Group(listOf { shape: Shape -> dev.glypher.app.ui.ToggleRow(shape, "Vibration", "Feel the dice land and the compass tick", s.toyHaptics) { on -> update { it.copy(toyHaptics = on) } } })
        }
    }
}


/** Dark or light launcher icon: two aliases of the main screen, one switched on at a time. */
@Composable
private fun AppIconChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pm = context.packageManager
    fun alias(name: String) = android.content.ComponentName(context, "dev.glypher.app.$name")
    var light by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(pm.getComponentEnabledSetting(alias("IconLight")) == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
    }
    fun pick(toLight: Boolean) {
        if (toLight == light) return
        val on = android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        val off = android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        // The one being switched on goes first, so there is never a moment without an icon.
        pm.setComponentEnabledSetting(alias(if (toLight) "IconLight" else "IconDark"), on, android.content.pm.PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(alias(if (toLight) "IconDark" else "IconLight"), off, android.content.pm.PackageManager.DONT_KILL_APP)
        light = toLight
    }
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        listOf(false to dev.glypher.app.R.mipmap.ic_launcher, true to dev.glypher.app.R.mipmap.ic_launcher_inverted).forEach { (isLight, res) ->
            val chosen = isLight == light
            val border by androidx.compose.animation.animateColorAsState(if (chosen) GlypherColors.White else GlypherColors.Card, label = "icon")
            androidx.compose.foundation.layout.Column(
                Modifier.weight(1f).press(androidx.compose.foundation.shape.RoundedCornerShape(24.dp), GlypherColors.Card) { pick(isLight) }
                    .border(2.dp, border, androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val bitmap = androidx.compose.runtime.remember(res) {
                    androidx.core.content.ContextCompat.getDrawable(context, res)?.let { d ->
                        android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 192, 192); d.draw(android.graphics.Canvas(b)) }.asImageBitmap()
                    }
                }
                bitmap?.let { androidx.compose.foundation.Image(it, null, Modifier.size(64.dp).clip(CircleShape)) }
                Text(if (isLight) "Light" else "Dark", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge, color = if (chosen) GlypherColors.White else GlypherColors.Muted)
            }
        }
    }
}
