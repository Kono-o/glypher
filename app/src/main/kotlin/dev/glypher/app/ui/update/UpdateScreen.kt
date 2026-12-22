package dev.glypher.app.ui.update

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.update.Release
import dev.glypher.app.update.UpdateState
import dev.glypher.app.update.Updater
import dev.glypher.app.update.Version
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Only Home presents automatic offers. Manual checks already show the same notes in Updates. */
@Composable
internal fun UpdatePrompt(updater: Updater, nav: Navigator) {
    val state by updater.state.collectAsStateWithLifecycle()
    val offer = (state as? UpdateState.Available)?.takeIf { it.prompt } ?: return
    val release = offer.release
    val later = { updater.dismissPrompt(offer) }
    AlertDialog(
        onDismissRequest = later,
        containerColor = GlypherColors.Card,
        titleContentColor = GlypherColors.White,
        title = { Text("Update to Glypher ${release.version}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val size = if (release.size > 0) "  ·  ${megabytes(release.size)}" else ""
                Text("Installed ${updater.installed}$size", color = GlypherColors.Muted)
                Text("What's new", style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                Notes(release.notes.ifBlank { "No release notes were provided." })
            }
        },
        dismissButton = { Pill("Later") { later() } },
        confirmButton = {
            Pill("Update", primary = true) {
                later()
                nav.go(Routes.UPDATE)
                updater.download(release)
            }
        },
    )
}

/** Looking for, fetching and installing a new version; and the party after it. */
@Composable
fun UpdateScreen(runtime: GlypherRuntime, nav: Navigator) {
    val context = LocalContext.current
    val updater = remember { Updater.get(context) }
    val state by updater.state.collectAsStateWithLifecycle()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val scope = rememberCoroutineScope()
    var came by rememberSaveable { mutableStateOf(Celebration.from?.toString()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        Celebration.from = null
        (state as? UpdateState.Available)?.let(updater::dismissPrompt)
        if (came == null && (state is UpdateState.Idle || state is UpdateState.Latest)) updater.check()
    }
    // Back from Android's "allow from this source" page: carry on with what was asked for.
    LifecycleResumeEffect(asking) {
        val now = updater.state.value
        if (asking && updater.mayInstall() && now is UpdateState.Ready) { asking = false; updater.install(now) }
        onPauseOrDispose {}
    }
    fun install(ready: UpdateState.Ready) { if (updater.mayInstall()) updater.install(ready) else { asking = true; updater.askToInstall(context) } }

    val party = came != null && state !is UpdateState.Checking
    /** Null while celebrating. */
    val shown = state.takeUnless { party }
    Box(Modifier.fillMaxSize()) {
        Page("Updates", nav::back) {
            item("stage") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Stage(runtime, state, party)
                    FadeText(
                        when (val s = shown) {
                            null -> "Welcome to ${updater.installed}"
                            is UpdateState.Available -> "Glypher ${s.release.version} is out"
                            is UpdateState.Downloading -> "Getting ${s.release.version}"
                            is UpdateState.Ready -> "${s.release.version} is ready"
                            is UpdateState.Installing -> "Installing"
                            is UpdateState.Failed -> "That didn't work"
                            UpdateState.Checking -> "Looking"
                            else -> "You're up to date"
                        },
                        Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineSmall, color = GlypherColors.White, textAlign = TextAlign.Center,
                    )
                    FadeText(
                        when (val s = shown) {
                            null -> "Updated from $came. Everything you made is where you left it."
                            is UpdateState.Available -> "You have ${updater.installed}. ${megabytes(s.release.size)} to download."
                            is UpdateState.Downloading -> "${megabytes(s.bytes)} of ${megabytes(s.release.size)}"
                            is UpdateState.Ready -> if (asking) "Allow Glypher to install updates, then come back." else "Glypher closes for a moment while Android swaps it over."
                            is UpdateState.Installing -> "Glypher closes by itself. Open it again to see what's new."
                            is UpdateState.Failed -> s.reason
                            UpdateState.Checking -> "Asking GitHub for the newest release"
                            else -> "Glypher ${updater.installed} is the newest there is."
                        },
                        Modifier.padding(top = 6.dp).heightIn(min = 42.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, textAlign = TextAlign.Center,
                    )
                    val part by animateFloatAsState(if (state is UpdateState.Ready || state is UpdateState.Installing) 1f else (state as? UpdateState.Downloading)?.part ?: 0f, tween(160), label = "part")
                    if (part > 0f || state is UpdateState.Downloading) DotBar(part, Modifier.padding(top = 14.dp))
                    androidx.compose.animation.AnimatedContent(
                        shown, Modifier.padding(top = 20.dp),
                        transitionSpec = { (androidx.compose.animation.fadeIn(tween(220)) + androidx.compose.animation.scaleIn(tween(220), initialScale = 0.9f)) togetherWith androidx.compose.animation.fadeOut(tween(120)) },
                        label = "actions",
                        contentKey = { it?.let { k -> k::class } to (it as? UpdateState.Failed)?.reason },
                    ) { target ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (val s = target) {
                            null -> Pill("Nice", primary = true) { came = null; nav.back() }
                            is UpdateState.Available -> Pill("Download", primary = true) { updater.download(s.release) }
                            is UpdateState.Downloading -> Pill("Stop") { updater.cancel() }
                            is UpdateState.Ready -> Pill("Install now", primary = true) { install(s) }
                            is UpdateState.Failed -> Pill("Try again", primary = true) { s.release?.let(updater::download) ?: updater.check() }
                            UpdateState.Checking, is UpdateState.Installing -> Unit
                            else -> Pill("Check again") { updater.check() }
                        }
                    }
                    }
                }
            }
            state.release()?.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                item("notes") {
                    SectionHeader("What's new")
                    Column(Modifier.padding(horizontal = 16.dp)) { Card { Notes(notes) } }
                }
            }
            item("settings") {
                SectionHeader("Automatically")
                Group(listOf<@Composable (Shape) -> Unit>(
                    { shape -> ToggleRow(shape, "Check for updates", "Checks each time you open Glypher and asks once per new version. You choose when to download and install.", settings.autoUpdate) { on -> scope.launch { runtime.settings.update { it.copy(autoUpdate = on) } } } },
                    { shape -> NavRow(shape, "All releases", "On GitHub, with the source") { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${Updater.PAGE}/releases"))) } },
                ))
            }
        }
        if (party) Confetti(Modifier.fillMaxSize())
    }
}

/** Set on the first start after an update, for this screen to pick up. */
internal object Celebration { var from: Version? = null }

private fun UpdateState.release(): Release? = when (this) {
    is UpdateState.Available -> release
    is UpdateState.Downloading -> release
    is UpdateState.Ready -> release
    is UpdateState.Installing -> release
    is UpdateState.Failed -> release
    else -> null
}

private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / 1_000_000.0)

/** The matrix acts out what's happening. */
@Composable
private fun Stage(runtime: GlypherRuntime, state: UpdateState, party: Boolean) {
    val scenes = LocalScenes.current
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val scene = when {
        party -> PARTY
        state is UpdateState.Checking -> LOOKING
        state is UpdateState.Downloading -> progress((state.part * 100).roundToInt())
        state is UpdateState.Available -> WAITING
        state is UpdateState.Ready -> scenes.firstOrNull { it.category == SceneCategory.SUCCESS && "download" in it.tags } ?: WAITING
        state is UpdateState.Installing -> INSTALLING
        else -> CALM
    }
    AnimatedContent(scene.id, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "stage") { id ->
        // The leaving picture keeps its own scene while it fades.
        val shown = remember(id) { scene }
        ScenePreview(if (id == scene.id) scene else shown, t, ctx, 208.dp)
    }
}

private fun scene(id: String, vararg layers: Layer) = Scene("update.$id", "Update", layers.toList())
private fun gen(kind: GeneratorKind, vararg p: Pair<String, Number>, opacity: Float = 1f) = Layer(kind.name, kind.name, GeneratorSource(kind, params = p.associate { (k, v) -> k to v.toDouble() }), opacity = opacity)
private fun progress(percent: Int) = scene(
    "progress",
    Layer("ring", "Ring", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "$percent", "pulse" to "true"))),
    Layer("number", "Number", TextSource("$percent", font = "3x5", mode = TextMode.STATIC)),
)
private val LOOKING = scene("looking", gen(GeneratorKind.RADAR, "periodMs" to 1800))
private val WAITING = scene("waiting", gen(GeneratorKind.RAIN, "periodMs" to 1500, "count" to 12))
private val INSTALLING = scene("installing", gen(GeneratorKind.GRAVITY, "periodMs" to 1400, "count" to 26))
private val PARTY = scene("party", gen(GeneratorKind.FIREWORKS, "periodMs" to 1700, "rockets" to 2, "style" to 5, "count" to 20))
private val CALM = scene("calm", gen(GeneratorKind.FIREFLIES, opacity = 0.9f))

/** Progress in the matrix's own squares. */
@Composable
private fun DotBar(part: Float, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val rows = 3
            val pitch = size.height / rows
            val columns = (size.width / pitch).toInt()
            val led = pitch * 0.76f
            val lit = part * columns * rows
            for (c in 0 until columns) for (r in 0 until rows) {
                val on = (lit - (c * rows + r)).coerceIn(0f, 1f)
                val tip = on > 0f && lit - (c * rows + r) < rows && part < 1f
                drawRoundRect(
                    if (on <= 0f) GlypherColors.LedOff else if (tip) GlypherColors.Red else Color.White.copy(alpha = 0.35f + 0.65f * on),
                    Offset(c * pitch, r * pitch), Size(led, led), CornerRadius(led * 0.14f),
                )
            }
        }
        Text("${(part * 100).roundToInt()}%", Modifier.padding(top = 10.dp), style = DotStyle, color = GlypherColors.White)
    }
}

/** Release notes: headings and bullets are all GitHub's Markdown needs here. */
@Composable
private fun Notes(markdown: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        markdown.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("<") && !it.startsWith("![") }.forEach { line ->
            val plain = line.replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1").replace("**", "").replace("`", "")
            when {
                plain.startsWith("#") -> Text(plain.trimStart('#', ' '), style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
                plain.startsWith("- ") || plain.startsWith("* ") -> Row {
                    Text("·", Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Red)
                    Text(plain.drop(2), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted)
                }
                else -> Text(plain, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted)
            }
        }
    }
}

private class Scrap(random: Random) {
    val left = random.nextBoolean()
    val delay = random.nextInt(0, 900)
    val angle = random.nextDouble(0.25, 0.62) * PI
    val power = random.nextDouble(0.75, 1.5)
    val size = random.nextDouble(5.0, 12.0)
    val spin = random.nextDouble(-540.0, 540.0)
    val sway = random.nextDouble(0.0, 6.28)
    val color = when (random.nextInt(6)) { 0 -> GlypherColors.Red; 1 -> GlypherColors.Muted; 2 -> GlypherColors.Faint; else -> GlypherColors.White }
}

/** LEDs shaken loose: two cannons of squares from the bottom corners, once. */
@Composable
private fun Confetti(modifier: Modifier) {
    val scraps = remember { Random(System.nanoTime()).let { r -> List(150) { Scrap(r) } } }
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (t < 6_500) withFrameMillis { t = it - start }
    }
    if (t < 6_500) Canvas(modifier) {
        scraps.forEach { s ->
            val age = (t - s.delay) / 1000f
            if (age < 0) return@forEach
            // Thrown hard, slowed by the air, then fluttering down.
            val reach = (1 - kotlin.math.exp(-2.2f * age)) * size.height * 0.62f * s.power.toFloat()
            val x = (if (s.left) 0f else size.width) + (if (s.left) 1 else -1) * reach * cos(s.angle).toFloat() * 0.9f + sin(age * 3 + s.sway).toFloat() * 14.dp.toPx() * age.coerceAtMost(1f)
            val y = size.height - reach * sin(s.angle).toFloat() + size.height * 0.085f * age * age
            val side = s.size.dp.toPx()
            rotate((s.spin * age).toFloat(), Offset(x, y)) {
                // Turning over in the air makes a square look thinner and wider by turns.
                val thin = kotlin.math.abs(cos(age * 5 + s.sway)).toFloat().coerceAtLeast(0.15f)
                drawRoundRect(s.color, Offset(x - side / 2, y - side * thin / 2), Size(side, side * thin), CornerRadius(side * 0.14f), alpha = ((6.5f - t / 1000f) / 1.2f).coerceIn(0f, 1f))
            }
        }
    }
}


/** Words that cross-fade and lift a little when they change, instead of snapping. */
@Composable
private fun FadeText(text: String, modifier: Modifier, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, textAlign: TextAlign) {
    androidx.compose.animation.AnimatedContent(
        text, modifier,
        transitionSpec = {
            (androidx.compose.animation.fadeIn(tween(240, 60)) + androidx.compose.animation.slideInVertically(tween(260)) { it / 3 }) togetherWith
                (androidx.compose.animation.fadeOut(tween(140)) + androidx.compose.animation.slideOutVertically(tween(200)) { -it / 4 })
        },
        contentAlignment = Alignment.Center, label = "words",
    ) { Text(it, style = style, color = color, textAlign = textAlign) }
}
