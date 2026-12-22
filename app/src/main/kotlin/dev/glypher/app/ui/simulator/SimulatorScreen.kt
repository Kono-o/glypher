package dev.glypher.app.ui.simulator

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.PlayIcon
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.people.pretendMessage
import dev.glypher.app.ui.people.ruleTitle
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.LookVariant
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.lasts
import dev.glypher.core.model.AppIds
import dev.glypher.app.ui.ConnectedEvent
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.Transitions
import dev.glypher.core.rules.ContextEvent
import dev.glypher.core.rules.RuleStatus
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Sample values so text in the glyphs has something to show while simulating. */
private val SAMPLES: Map<ContextKey, Map<String, String>> = mapOf(
    ContextKey.CALL_RINGING to mapOf("call.name" to "Sam"),
    ContextKey.CALL_ACTIVE to mapOf("call.name" to "Sam"),
    ContextKey.LIVE_PROGRESS to mapOf("progress.percent" to "60"),
    ContextKey.MEDIA_PLAYING to mapOf("media.title" to "Sample song", "media.artist" to "Glypher"),
    ContextKey.BLUETOOTH_PAIRING to mapOf("bluetooth.name" to "Ear (3)"),
)

internal fun GlypherRuntime.setSimulated(key: ContextKey, on: Boolean, values: Map<String, String> = emptyMap()) =
    if (on) hub.simulate(key, true, SAMPLES[key].orEmpty() + values) else hub.simulate(key, null)

private fun GlypherRuntime.fire(event: EventKey, app: String? = "simulator", person: String? = null) =
    hub.emitNow { ContextEvent(event, it, sourcePackage = app, attributes = person?.let { p -> mapOf(ContextEvent.PERSON to p) }.orEmpty()) }

/** A little film: things happening to the phone, one after the other. */
private class Film(val title: String, val about: String, val play: suspend GlypherRuntime.(say: (String) -> Unit) -> Unit)

private val FILMS = listOf(
    Film("A call comes in", "Rings, you answer, you hang up") { say ->
        say("Ringing"); setSimulated(ContextKey.CALL_RINGING, true); delay(5_000)
        say("Answered"); setSimulated(ContextKey.CALL_ACTIVE, true); setSimulated(ContextKey.CALL_RINGING, false); delay(7_000)
        say("Hung up"); setSimulated(ContextKey.CALL_ACTIVE, false); fire(EventKey.CALL_ENDED, person = "Sam"); delay(3_500)
    },
    Film("Charge up", "Plug in at 8%, fill up, unplug") { say ->
        hub.simulateBattery(8)
        say("Plugged in"); fire(EventKey.CHARGER_CONNECTED); setSimulated(ContextKey.CHARGING, true); delay(3_000)
        for (level in 8..100 step 4) { say("Charging · $level%"); hub.simulateBattery(level); delay(330) }
        say("Full"); hub.simulateBattery(100); setSimulated(ContextKey.CHARGING, false); fire(EventKey.BATTERY_FULL); delay(3_500)
        say("Unplugged"); fire(EventKey.CHARGER_DISCONNECTED); delay(3_000)
        hub.simulateBattery(null)
    },
    Film("Put your buds in", "Pair, connect, play, take them out") { say ->
        say("Looking for earbuds"); setSimulated(ContextKey.BLUETOOTH_SCANNING, true); delay(3_500)
        say("Pairing"); setSimulated(ContextKey.BLUETOOTH_PAIRING, true); setSimulated(ContextKey.BLUETOOTH_SCANNING, false); delay(3_500)
        say("Paired"); setSimulated(ContextKey.BLUETOOTH_PAIRING, false); fire(EventKey.BLUETOOTH_PAIRED); delay(3_000)
        say("Earphones in"); fire(EventKey.HEADPHONES_CONNECTED); delay(2_500)
        say("Music"); setSimulated(ContextKey.MEDIA_PLAYING, true); delay(6_000)
        say("Earphones out"); setSimulated(ContextKey.MEDIA_PLAYING, false); fire(EventKey.HEADPHONES_DISCONNECTED); delay(3_000)
    },
    Film("Out with the camera", "Scan a code, take pictures, shoot a video") { say ->
        setSimulated(ContextKey.CAMERA_IN_USE, true)
        say("Scanning a code"); setSimulated(ContextKey.QR_SCANNING, true); delay(3_500); setSimulated(ContextKey.QR_SCANNING, false)
        say("Camera open"); delay(2_500)
        repeat(4) { say("Picture ${it + 1}"); fire(EventKey.PHOTO_TAKEN); delay(2_300) }
        say("Filming"); setSimulated(ContextKey.VIDEO_RECORDING, true); fire(EventKey.VIDEO_STARTED); delay(5_000)
        say("Cut"); setSimulated(ContextKey.VIDEO_RECORDING, false); fire(EventKey.VIDEO_SAVED); delay(3_000)
        setSimulated(ContextKey.CAMERA_IN_USE, false)
    },
    Film("Evening", "Torch, dark theme, quiet, flight") { say ->
        say("Flashlight on"); fire(EventKey.TORCH_ON); delay(2_600)
        say("Flashlight off"); fire(EventKey.TORCH_OFF); delay(2_600)
        say("Dark theme"); fire(EventKey.DARK_ON); delay(3_000)
        say("Do Not Disturb"); fire(EventKey.DND_ON); delay(3_000)
        say("Silent"); fire(EventKey.SILENT_ON); delay(3_000)
        say("Taking off"); fire(EventKey.AIRPLANE_ON); delay(3_200)
        say("Landed"); fire(EventKey.AIRPLANE_OFF); delay(3_200)
        say("Morning"); setSimulated(ContextKey.ALARM_RINGING, true); delay(3_500); setSimulated(ContextKey.ALARM_RINGING, false); fire(EventKey.ALARM_STOPPED); delay(2_800)
        say("Light theme"); fire(EventKey.DARK_OFF); delay(2_800)
    },
    Film("Dinner's coming", "A delivery on its way while messages arrive") { say ->
        for (p in 0..100 step 5) {
            say("On its way · $p%")
            setSimulated(ContextKey.LIVE_PROGRESS, true, mapOf("progress.percent" to "$p"))
            if (p == 35 || p == 70) fire(EventKey.NOTIFICATION, person = "Sam")
            delay(500)
        }
        say("Arrived"); setSimulated(ContextKey.LIVE_PROGRESS, false); fire(EventKey.PROGRESS_DONE); delay(3_000)
    },
)

/** Pretend anything is happening, and see what the matrix shows and why. */
@Composable
fun SimulatorScreen(runtime: GlypherRuntime, nav: Navigator) {
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val battery by runtime.hub.simulatedBattery.collectAsStateWithLifecycle()
    val going by runtime.hub.snapshot.collectAsStateWithLifecycle()
    val allApps by runtime.packs.apps.collectAsStateWithLifecycle()
    val connected = allApps.values.sortedBy { it.pack.name.lowercase() }
    val scope = rememberCoroutineScope()
    val scenes = LocalScenes.current.associateBy { it.id }
    val profile = rememberActiveProfile(runtime).profile
    val events = remember(profile) { GlyphEvent.all(profile) }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var film by remember { mutableStateOf<Job?>(null) }
    var caption by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Film?>(null) }
    var percent by rememberSaveable { mutableIntStateOf(60) }

    fun stop() { film?.cancel(); film = null; playing = null; caption = null; runtime.hub.clearSimulation() }
    fun roll(f: Film) {
        stop()
        playing = f
        film = scope.launch { f.play(runtime) { caption = it }; stop() }
    }
    // Leaving must not leave a pretend call behind that outlives its film.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (film?.isActive == true) { film?.cancel(); runtime.hub.clearSimulation() } } }

    fun title(ruleId: String?) = if (ruleId == null || ruleId == "idle") "Idle" else events.firstOrNull { it.ruleId == ruleId }?.title ?: "Rule"

    Page("Simulator", nav::back, actions = {
        if (overrides.isNotEmpty() || battery != null || film != null) Pill("Stop all", primary = true) { stop() }
    }, pinned = {
        // The matrix centre stage, what it's showing under it, and the stack as small chips.
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(GlypherColors.Card, RoundedCornerShape(28.dp)).padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val p = director.presentation
            MatrixView(director.frame, Modifier.size(150.dp), "Live matrix")
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (caption != null) Box(Modifier.padding(end = 8.dp).size(7.dp).background(GlypherColors.Red, CircleShape))
                Text((caption ?: title(p.key)).uppercase(), style = DotStyle.copy(fontSize = 15.sp, letterSpacing = 0.5.sp), color = if (caption != null) GlypherColors.White else GlypherColors.Muted, maxLines = 1)
            }
            Text(scenes[p.sceneId ?: director.decision?.base?.sceneId]?.name ?: "Dark", style = MaterialTheme.typography.titleLarge, color = GlypherColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val stage = when {
                p.transition != null -> "${Transitions.label(p.transition!!)}${p.fromKey?.let { " from ${title(it)}" }.orEmpty()}"
                p.phase == Presenter.Phase.ENTER -> "Intro"
                p.phase == Presenter.Phase.EXIT -> "Outro"
                else -> null
            }
            Text(stage ?: " ", style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
            val stack = director.trace.filter { it.status == RuleStatus.SHOWING || it.status == RuleStatus.ACTIVE_HIDDEN }
            if (stack.isNotEmpty()) Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                stack.forEach { r ->
                    val lit = r.status == RuleStatus.SHOWING
                    Row(
                        Modifier.background(if (lit) GlypherColors.White else GlypherColors.Black, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title(r.ruleId) + if (lit) "" else " · waiting", style = MaterialTheme.typography.labelMedium, color = if (lit) GlypherColors.Black else GlypherColors.Muted, maxLines = 1)
                    }
                }
            }
        }
        Choices(listOf("Stories", "Ongoing" + overrides.count { it.value }.let { if (it > 0) " · $it" else "" }, "Moments"), tab) { tab = it }
    }, section = tab) {
        when (tab) {
            0 -> {
                items(FILMS, key = { it.title }) { f ->
                    val on = playing == f
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().press(RoundedCornerShape(22.dp), GlypherColors.Card) { if (on) stop() else roll(f) }
                            .border(1.5.dp, if (on) GlypherColors.Red else GlypherColors.Card, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(40.dp).background(if (on) GlypherColors.Red else GlypherColors.White, CircleShape), contentAlignment = Alignment.Center) {
                            PlayIcon(on, if (on) GlypherColors.White else GlypherColors.Black)
                        }
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(f.title, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                            Text(if (on) caption.orEmpty() else f.about, style = MaterialTheme.typography.bodySmall, color = if (on) GlypherColors.Red else GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item("values") {
                    SectionHeader("Pretend values")
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Card {
                            ValueSlider("Battery", battery ?: ctx.values["battery.level"]?.toIntOrNull() ?: 50, battery != null) { runtime.hub.simulateBattery(it) }
                            ValueSlider("Progress", percent, overrides[ContextKey.LIVE_PROGRESS] == true) {
                                percent = it
                                runtime.setSimulated(ContextKey.LIVE_PROGRESS, true, mapOf("progress.percent" to "$it"))
                            }
                        }
                    }
                }
                // Connected apps' values, set by hand as if the app had sent them.
                connected.filter { it.pack.values.isNotEmpty() && (it.isOn || it.isProject) }.forEach { app ->
                    item("app.${app.owner}") {
                        SectionHeader(app.pack.name.ifBlank { app.owner })
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Card { app.pack.values.forEach { v -> dev.glypher.app.ui.connect.TryValue(runtime, app.owner, v) } }
                        }
                    }
                }
            }
            else -> {
                val shown = events.filter { if (tab == 1) it.trigger?.lasts == true else it.trigger?.lasts == false }.distinctBy { it.trigger }
                if (tab == 2) {
                    val variants = events.filter { it.trigger == OnEvent(EventKey.NOTIFICATION) }.flatMap { m -> profile?.let(m::action)?.variants.orEmpty() }
                    val people = profile?.who.orEmpty().filter { it.enabled && it.isReady && (it.messageSceneId != null || it.signalSceneId != null) }
                    if (variants.isNotEmpty() || people.isNotEmpty()) item("who") {
                        SectionHeader("Messages from")
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            people.forEach { w ->
                                // Their picture and name, the way they show up in People & apps.
                                Row(
                                    Modifier.press(CircleShape, GlypherColors.Card) { runtime.pretendMessage(w) }.padding(start = 6.dp, end = 16.dp).heightIn(min = 44.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    dev.glypher.app.ui.people.Avatar(w.names.firstOrNull() ?: ruleTitle(w), 32)
                                    Text(ruleTitle(w), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelLarge, color = GlypherColors.White)
                                }
                            }
                            variants.forEach { v ->
                                Pill(v.label) { if (v.match == LookVariant.Match.APP) runtime.fire(EventKey.NOTIFICATION, v.value) else runtime.fire(EventKey.NOTIFICATION, person = v.value) }
                            }
                        }
                    }
                }
                shown.groupBy { it.group }.toSortedMap().forEach { (group, inGroup) ->
                item("g.$group") { SectionHeader(group.title) }
                items(inGroup.chunked(4), key = { it.first().key }) { row ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { m ->
                            val key = (m.trigger as? WhileContext)?.context
                            val on = key != null && overrides[key] == true || m is ConnectedEvent && AppIds.state(m.owner, m.event) in going.apps
                            val enabled = profile?.let(m::isOn) == true
                            val lit = director.presentation.key == m.ruleId || director.decision?.overlays.orEmpty().any { it.ruleId == m.ruleId }
                            Column(
                                Modifier.weight(1f).press(RoundedCornerShape(22.dp), if (on) GlypherColors.CardPressed else GlypherColors.Card) {
                                    if (m is ConnectedEvent) runtime.apps.tryOut(m.owner, m.event) else if (key != null) runtime.setSimulated(key, !on) else (m.trigger as? OnEvent)?.let { runtime.fire(it.event) }
                                }
                                    .border(1.5.dp, if (lit) GlypherColors.Red else if (on) GlypherColors.White else GlypherColors.Card, RoundedCornerShape(22.dp))
                                    .semantics { contentDescription = m.title + if (on) ", on" else "" }
                                    .graphicsLayer { alpha = if (enabled) 1f else 0.45f }.padding(horizontal = 4.dp, vertical = 10.dp).heightIn(min = 96.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                ScenePreview(scenes[profile?.let(m::sceneId)], t, ctx, 48.dp)
                                Text(m.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall, color = GlypherColors.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (!enabled) Text("OFF", style = MaterialTheme.typography.labelSmall, color = GlypherColors.Muted)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun ValueSlider(label: String, value: Int, on: Boolean, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(84.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
        Slider(
            value.toFloat(), { onChange(it.roundToInt()) }, Modifier.weight(1f), valueRange = 0f..100f,
            colors = SliderDefaults.colors(thumbColor = GlypherColors.White, activeTrackColor = GlypherColors.White, inactiveTrackColor = GlypherColors.Outline),
        )
        Text("$value%", Modifier.width(52.dp), style = MaterialTheme.typography.labelMedium, color = if (on) GlypherColors.White else GlypherColors.Faint, textAlign = TextAlign.End)
    }
}
