package dev.glypher.app.ui.connect

import android.widget.Toast
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.EventPreview
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.people.rememberAppFace
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberConfirmDelete
import dev.glypher.app.ui.rememberDeleteGlyph
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.studio.CommitSlider
import dev.glypher.app.ui.studio.Field
import dev.glypher.app.ui.studio.PillRow
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.AppEvent
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.AppTimer
import dev.glypher.core.model.AppValue
import dev.glypher.core.model.ConnectedApp
import dev.glypher.core.model.GlyphFormatException
import dev.glypher.core.model.Scene
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val GUIDE = "https://kono-o.github.io/glypher/"

/** Apps that plug in, and packs being made here. */
@Composable
fun ConnectScreen(runtime: GlypherRuntime, nav: Navigator) {
    val all by runtime.packs.apps.collectAsStateWithLifecycle()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val apps = all.values.filter { !it.isProject }.sortedWith(compareBy({ it.access != ConnectedApp.Access.ASK }, { it.pack.name.lowercase() }))
    val projects = all.values.filter { it.isProject }.sortedBy { it.pack.name.lowercase() }
    var naming by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { owner -> AskSheet(runtime, owner) { asking = null } }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { runtime.apps.scan() } } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val result = try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(AppPack.MAX_CHARS + 1) } ?: throw GlyphFormatException("The file can't be opened")
                Result.success(runtime.apps.import(bytes.decodeToString()))
            } catch (e: GlyphFormatException) { Result.failure(e) } catch (e: java.io.IOException) { Result.failure(e) }
            withContext(Dispatchers.Main) {
                result.onSuccess { nav.go(Routes.app(it.owner)) }.onFailure { Toast.makeText(context, it.message ?: "That didn't work", Toast.LENGTH_LONG).show() }
            }
        }
    }
    if (naming) NameDialog("New project", "Name of your app", "Create", { naming = false }) { name -> naming = false; nav.go(Routes.app(runtime.apps.newProject(name).owner)) }

    Page("Connected apps", nav::back) {
        item("about") {
            Text(
                "Apps that support Glypher can show their own events on the matrix. They appear here on their own once installed, and show nothing until you allow them.",
                Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        item("apps") {
            if (apps.isEmpty()) Column(Modifier.padding(horizontal = 16.dp)) { Card {
                Text("NONE YET", Modifier.fillMaxWidth(), style = DotStyle, textAlign = TextAlign.Center)
                Text("None of your apps support Glypher so far.", Modifier.fillMaxWidth().padding(top = 4.dp), color = GlypherColors.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            } }
            else Group(apps.map { a ->
                { shape: Shape ->
                    NavRow(shape, a.pack.name.ifBlank { a.owner }, when (a.access) {
                        ConnectedApp.Access.ASK -> "Waiting for your OK"
                        ConnectedApp.Access.ALLOWED -> count(a.pack.events.size, "event")
                        ConnectedApp.Access.DENIED -> "Off"
                    }, leading = { AppIcon(a.owner) }) { if (a.access == ConnectedApp.Access.ASK) asking = a.owner else nav.go(Routes.app(a.owner)) }
                }
            })
        }
        item("make") {
            SectionHeader("Make your own")
            Text(
                "Building an app? Design its glyphs, events and values here, try them on the matrix, then export one file to put in it.",
                Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
            Group(
                projects.map<ConnectedApp, @Composable (Shape) -> Unit> { p ->
                    { shape -> NavRow(shape, p.pack.name.ifBlank { p.owner }, "${count(p.pack.events.size, "event")}, ${count(p.pack.glyphs.size, "glyph")}") { nav.go(Routes.app(p.owner)) } }
                } + listOf<@Composable (Shape) -> Unit>(
                    { shape -> NavRow(shape, "New project") { naming = true } },
                    { shape -> NavRow(shape, "Open a pack", "A .glypher file from someone else") { open.launch(arrayOf("*/*")) } },
                    { shape -> NavRow(shape, "Developer guide", "How to add Glypher to an app") { browse(context, GUIDE) } },
                ),
            )
        }
        item("automation") {
            SectionHeader("Automation")
            Group(listOf { shape: Shape ->
                ToggleRow(shape, "Tasker and similar", "Let automation apps play the events of your projects", settings.automation) { on -> scope.launch { runtime.settings.update { it.copy(automation = on) } } }
            })
        }
    }
}

private fun count(n: Int, what: String) = if (n == 0) "no ${what}s" else "$n $what${if (n == 1) "" else "s"}"

private fun browse(context: android.content.Context, url: String) {
    try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (e: android.content.ActivityNotFoundException) { Toast.makeText(context, url, Toast.LENGTH_LONG).show() }
}

@Composable
internal fun AppIcon(owner: String, size: Int = 44, name: String = "") {
    val icon = rememberAppFace(owner)?.icon
    if (icon != null) Image(icon, null, Modifier.size(size.dp).clip(CircleShape))
    // A project has no icon yet: its first letter stands in.
    else Box(Modifier.size(size.dp).background(GlypherColors.Card, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = DotStyle, color = GlypherColors.White)
    }
}

@Composable
private fun NameDialog(title: String, label: String, done: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, title = { Text(title) }, text = { Field(label, name) { name = it } },
        confirmButton = { Pill(done, primary = true) { if (name.isNotBlank()) onDone(name.trim()) } }, dismissButton = { Pill("Cancel", onClick = onClose) },
    )
}

/**
 * "Let Pitch use the matrix?", with what it would show, playing. Slides up over Glypher, or over the app that
 * asks. Swiping it away decides nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskSheet(runtime: GlypherRuntime, owner: String, onDone: (allowed: Boolean?) -> Unit) {
    val app = runtime.packs[owner] ?: return
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scenes = remember(app) { app.whole.scenes(owner).associateBy { it.id } + BuiltInPresets.scenes.associateBy { it.id } }
    // What the phone calls the app, which an app can't choose per message; its pack could claim anything.
    val name = rememberAppFace(owner)?.name ?: app.pack.name
    fun decide(allowed: Boolean) {
        runtime.apps.setAccess(owner, if (allowed) ConnectedApp.Access.ALLOWED else ConnectedApp.Access.DENIED)
        scope.launch { sheet.hide() }.invokeOnCompletion { onDone(allowed) }
    }
    ModalBottomSheet({ onDone(null) }, sheetState = sheet, containerColor = GlypherColors.Card, contentColor = GlypherColors.White, dragHandle = null) {
        val t = rememberPreviewTime()
        val ctx = rememberPreviewContext(runtime)
        Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(owner, 52, name)
            Text("Let $name use the matrix?", Modifier.padding(horizontal = 24.dp).padding(top = 14.dp), style = MaterialTheme.typography.titleLarge, color = GlypherColors.White, textAlign = TextAlign.Center)
            Text("Calls and alarms still come first, and you can change its glyphs", Modifier.padding(horizontal = 24.dp).padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, textAlign = TextAlign.Center)
            Row(Modifier.padding(vertical = 22.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                app.whole.rules(owner).forEach { rule ->
                    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ScenePreview(scenes[rule.action.sceneId], t, ctx, 84.dp)
                        Text(rule.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Don't allow", Modifier.weight(1f), fill = GlypherColors.Outline) { decide(false) }
                Pill("Allow", Modifier.weight(1f), primary = true) { decide(true) }
            }
        }
    }
}

/** One app or project: its events, values and glyphs. A project can be changed; an app's can be made one's own. */
@Composable
fun AppScreen(runtime: GlypherRuntime, owner: String, nav: Navigator) {
    val all by runtime.packs.apps.collectAsStateWithLifecycle()
    val app = all[owner] ?: return Page("", nav::back) {}
    val project = app.isProject
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val said = try {
                val text = runtime.apps.export(owner)
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: throw java.io.IOException("The file can't be written")
                "Saved. Put it in your app as assets/app.glypher"
            } catch (e: GlyphFormatException) { e.message } catch (e: java.io.IOException) { e.message }
            withContext(Dispatchers.Main) { Toast.makeText(context, said ?: "That didn't work", Toast.LENGTH_LONG).show() }
        }
    }
    Page(app.pack.name.ifBlank { owner }, nav::back, actions = {
        if (project) Pill("Export", primary = true) { save.launch("$owner.${AppPack.EXTENSION}") }
        else Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Let ${app.pack.name} use the matrix" }) {
            NothingSwitch(app.isOn, { on -> runtime.apps.setAccess(owner, if (on) ConnectedApp.Access.ALLOWED else ConnectedApp.Access.DENIED) })
        }
    }, pinned = {
        Column {
            Choices(listOf("Events", "Values", "Glyphs", "About"), tab) { tab = it }
        }
    }, section = tab) {
        when (tab) {
            0 -> events(runtime, app, nav)
            1 -> values(runtime, app)
            2 -> item("glyphs") { Glyphs(runtime, app, nav) }
            else -> item("about") { AboutPack(runtime, app, nav) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.events(runtime: GlypherRuntime, app: ConnectedApp, nav: Navigator) {
    if (app.isProject) item("add") {
        var adding by remember { mutableStateOf<AppEvent.Kind?>(null) }
        adding?.let { kind ->
            val moment = kind == AppEvent.Kind.MOMENT
            NameDialog(if (moment) "New moment" else "New state", if (moment) "What happened, like “Set done”" else "What is going on, like “Resting”", "Add", { adding = null }) { name ->
                adding = null
                runtime.apps.editPack(app.owner) { p ->
                    p.copy(events = p.events + AppEvent(AppPack.idFor(name, p.events.map { it.id }), name, kind = kind, glyph = if (moment) "builtin.success.thumb" else "builtin.ambient.plasma"))
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("+ Moment", Modifier.weight(1f)) { adding = AppEvent.Kind.MOMENT }
            Pill("+ State", Modifier.weight(1f)) { adding = AppEvent.Kind.STATE }
        }
        if (app.pack.events.isEmpty()) Hint("A moment happens and is over: a set done, a goal scored. A state goes on until it stops: resting, on the way.")
    }
    itemsIndexed(app.pack.events, key = { _, e -> e.id }) { i, e ->
        Box(Modifier.padding(horizontal = 16.dp, vertical = 1.5.dp)) { EventItem(runtime, app, e, groupShape(i, app.pack.events.size), nav) }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
private fun Hint(text: String) = Unit // The screens speak for themselves; kept so call sites stay readable.

/** One event, the way Home lists them: tap for its glyph and style, play to try it, switch it off. */
@Composable
private fun EventItem(runtime: GlypherRuntime, app: ConnectedApp, e: AppEvent, shape: Shape, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val scenes = LocalScenes.current
    val snapshot by runtime.hub.snapshot.collectAsStateWithLifecycle()
    val confirm = rememberConfirmDelete()
    val rule = profile?.rules?.firstOrNull { it.id == AppIds.rule(app.owner, e.id) }
    val state = e.kind == AppEvent.Kind.STATE
    val going = AppIds.state(app.owner, e.id) in snapshot.apps
    val name = e.name.ifBlank { e.id }
    val works = app.isOn && rule?.enabled == true
    Column(Modifier.clip(shape).background(GlypherColors.Card)) {
        Row(
            Modifier.fillMaxWidth().then(if (rule != null) Modifier.press(shape, GlypherColors.Card) { nav.go("context/${rule.id}") } else Modifier).heightIn(min = 80.dp).padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EventPreview(scenes.firstOrNull { it.id == rule?.action?.sceneId }, works, rememberPreviewContext(runtime), 54.dp)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = if (works) GlypherColors.White else GlypherColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (going) Text("Showing now", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Red)
                else if (app.isProject) SelectionContainer { Text("${if (state) "state" else "moment"} · ${e.id}", style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted) }
                else if (e.about.isNotBlank()) Text(e.about, style = MaterialTheme.typography.bodyMedium, color = if (works) GlypherColors.Muted else GlypherColors.Faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (app.isProject) IconTap("Delete $name", { confirm(name, null) { runtime.apps.editPack(app.owner) { p -> p.copy(events = p.events.filterNot { it.id == e.id }.map { if (it.then == e.id) it.copy(then = null) else it }) } } }) { TrashIcon() }
            else if (rule != null) NothingSwitch(rule.enabled, { on -> active.save(profile.copy(rules = profile.rules.map { if (it.id == rule.id) it.copy(enabled = on) else it })) }, enabled = app.isOn)
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = if (state && app.isProject && app.pack.values.any { it.kind == AppValue.Kind.TIMER }) 16.dp else 0.dp)) {
            if (state && app.isProject) {
                val timers = app.pack.values.filter { it.kind == AppValue.Kind.TIMER }
                fun change(f: (AppEvent) -> AppEvent) = runtime.apps.editPack(app.owner) { p -> p.copy(events = p.events.map { if (it.id == e.id) f(it) else it }) }
                if (timers.isNotEmpty()) {
                    Label("Ends when this runs out")
                    PillRow(listOf<Pair<String, String?>>("Nothing" to null) + timers.map { it.name.ifBlank { it.id } to it.id }, e.endsWith) { v -> change { it.copy(endsWith = v, then = it.then.takeIf { v != null }) } }
                }
                val moments = app.pack.events.filter { it.kind == AppEvent.Kind.MOMENT }
                if (e.endsWith != null && moments.isNotEmpty()) {
                    Label("Then play")
                    PillRow(listOf<Pair<String, String?>>("Nothing" to null) + moments.map { it.name.ifBlank { it.id } to it.id }, e.then) { v -> change { it.copy(then = v) } }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)

private fun androidx.compose.foundation.lazy.LazyListScope.values(runtime: GlypherRuntime, app: ConnectedApp) {
    if (app.isProject) item("add") {
        var adding by remember { mutableStateOf<AppValue.Kind?>(null) }
        adding?.let { kind ->
            NameDialog("New ${label(kind).lowercase()}", "Name, like “${when (kind) { AppValue.Kind.NUMBER -> "Reps"; AppValue.Kind.TIMER -> "Rest"; AppValue.Kind.TEXT -> "Exercise" }}”", "Add", { adding = null }) { name ->
                adding = null
                runtime.apps.editPack(app.owner) { p ->
                    p.copy(values = p.values + AppValue(AppPack.idFor(name, p.values.map { it.id }), name, kind, when (kind) { AppValue.Kind.NUMBER -> "12"; AppValue.Kind.TIMER -> "90"; AppValue.Kind.TEXT -> name }))
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AppValue.Kind.NUMBER, AppValue.Kind.TIMER, AppValue.Kind.TEXT).forEach { k -> Pill("+ ${label(k)}", Modifier.weight(1f)) { adding = k } }
        }
        Hint(if (app.pack.values.isEmpty()) "Values are what your app keeps up to date: reps, a rest timer, the name of a song. Add one and it appears in Studio, ready to put on a gauge or in a text." else "Drag or type to see your glyphs change. In Studio you'll find these first in the lists of live values.")
    } else if (app.pack.values.isEmpty()) item("none") { Hint("This app has no live values.") }
    else item("hint") { Hint("You can use these in your own glyphs, too: they are first in Studio's lists of live values.") }
    items(app.pack.values, key = { it.id }) { v ->
        val confirm = rememberConfirmDelete()
        fun edit(f: (AppValue) -> AppValue) = runtime.apps.editPack(app.owner) { p -> p.copy(values = p.values.map { if (it.id == v.id) f(it) else it }) }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(v.name.ifBlank { v.id }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                Text(label(v.kind), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
                if (app.isProject) IconTap("Delete ${v.name}", { confirm(v.name, "Glyphs that use it will show nothing in its place.") { runtime.apps.editPack(app.owner) { p -> p.copy(values = p.values.filterNot { it.id == v.id }, events = p.events.map { if (it.endsWith == v.id) it.copy(endsWith = null, then = null) else it }) } } }) { TrashIcon() }
            }
            if (v.about.isNotBlank()) Text(v.about, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            ValueFacts(runtime, app.owner, v)
            if (app.isProject) {
                var about by remember(v.id) { mutableStateOf(v.about) }
                Field("What it is", about) { t -> about = t; edit { it.copy(about = t.trim()) } }
                if (v.kind == AppValue.Kind.NUMBER) {
                    var unit by remember(v.id) { mutableStateOf(v.unit) }
                    Field("Unit, like reps or kg", unit) { t -> unit = t; edit { it.copy(unit = t.trim()) } }
                    CommitSlider("Smallest it gets", v.min.toFloat(), -100f..100f, { "${it.roundToInt()}" }) { m -> edit { it.copy(min = minOf(m.roundToInt().toDouble(), it.max - it.step)) } }
                    CommitSlider("Largest it gets", v.max.toFloat(), 1f..500f, { "${it.roundToInt()}" }) { m -> edit { it.copy(max = maxOf(m.roundToInt().toDouble(), it.min + it.step)) } }
                }
                if (v.kind == AppValue.Kind.TIMER) CommitSlider("Usual length", v.sample.toFloatOrNull() ?: 90f, 5f..600f, { "${it.roundToInt()} s" }) { sec -> edit { it.copy(sample = "${sec.roundToInt()}") } }
            }
        } }
    }
}

/** What a value is and what it says right now; reading only, setting it by hand is for the simulator. */
@Composable
private fun ValueFacts(runtime: GlypherRuntime, owner: String, v: AppValue) {
    val snapshot by runtime.hub.snapshot.collectAsStateWithLifecycle()
    val raw = snapshot.values[AppIds.value(owner, v)]
    val t = rememberPreviewTime()
    val facts = when (v.kind) {
        AppValue.Kind.NUMBER -> listOfNotNull(v.range(), v.step.takeIf { it != 1.0 }?.let { "steps of ${v.num(it)}" })
        AppValue.Kind.TIMER -> listOf("counts down, usually from ${v.sample.toLongOrNull() ?: 90} s")
        AppValue.Kind.TEXT -> listOf(if (v.choices.isEmpty()) "any text" else "one of " + v.choices.joinToString(", "))
    }
    Text(facts.joinToString(" · "), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Faint)
    val now = when (v.kind) {
        AppValue.Kind.TIMER -> remember(raw, t / 250) { raw?.let { AppTimer.read(it, null, System.currentTimeMillis()) } }
        else -> raw
    }
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (now == null) "Not sent yet" else "Now", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
        Spacer(Modifier.weight(1f))
        if (now != null) Text(now + if (v.kind == AppValue.Kind.NUMBER && v.unit.isNotBlank()) " ${v.unit}" else "", style = DotStyle, color = GlypherColors.White)
    }
    if (v.kind == AppValue.Kind.NUMBER) {
        val part = ((now?.toDoubleOrNull() ?: v.min) - v.min) / (v.max - v.min).coerceAtLeast(1e-9)
        LedBar(part.toFloat().coerceIn(0f, 1f), Modifier.padding(top = 10.dp))
    }
}

/** Where a number sits in its range, as a row of LEDs. */
@Composable
private fun LedBar(part: Float, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val pitch = size.height * 1.4f
        val count = (size.width / pitch).toInt().coerceAtLeast(1)
        val lit = (part * count).roundToInt()
        for (i in 0 until count) drawRoundRect(
            if (i < lit) androidx.compose.ui.graphics.Color.White else GlypherColors.LedOff,
            androidx.compose.ui.geometry.Offset(i * pitch, 0f), androidx.compose.ui.geometry.Size(size.height, size.height),
            androidx.compose.ui.geometry.CornerRadius(size.height * 0.2f),
        )
    }
}

private fun label(k: AppValue.Kind) = when (k) { AppValue.Kind.NUMBER -> "Number"; AppValue.Kind.TIMER -> "Timer"; AppValue.Kind.TEXT -> "Text" }

/** Sets a value by hand, exactly as if the app had sent it. */
@Composable
fun TryValue(runtime: GlypherRuntime, owner: String, v: AppValue) {
    val snapshot by runtime.hub.snapshot.collectAsStateWithLifecycle()
    val now = snapshot.values[AppIds.value(owner, v)]
    val name = v.name.ifBlank { v.id }
    fun send(text: String) { runtime.apps.desk.update(owner, mapOf(v.id to text)) }
    when (v.kind) {
        AppValue.Kind.NUMBER -> {
            fun snap(x: Float) = (v.min + Math.round((x - v.min) / v.step) * v.step).coerceIn(v.min, v.max)
            CommitSlider(name, ((now ?: v.sample).toFloatOrNull() ?: v.min.toFloat()).coerceIn(v.min.toFloat(), v.max.toFloat()), v.min.toFloat()..maxOf(v.max.toFloat(), v.min.toFloat() + 1), { v.num(snap(it)) + if (v.unit.isBlank()) "" else " ${v.unit}" }) { send(v.num(snap(it))) }
        }
        AppValue.Kind.TEXT -> if (v.choices.isNotEmpty()) Column {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                v.choices.forEach { c -> Pill(c, selected = c == now) { send(c) } }
            }
        } else {
            var text by remember(owner, v.id) { mutableStateOf(now ?: v.sample) }
            Field(name, text) { text = it; send(it) }
        }
        AppValue.Kind.TIMER -> Row(verticalAlignment = Alignment.CenterVertically) {
            val t = rememberPreviewTime()
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            Text(remember(now, t / 250) { now?.let { AppTimer.read(it, null, System.currentTimeMillis()) } ?: "–" }, Modifier.padding(horizontal = 14.dp), style = DotStyle)
            Pill("Start") { System.currentTimeMillis().let { send(AppTimer.until(it, it + (v.sample.toLongOrNull() ?: 90) * 1000)) } }
        }
    }
}

@Composable
private fun Glyphs(runtime: GlypherRuntime, app: ConnectedApp, nav: Navigator) {
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val delete = rememberDeleteGlyph(runtime)
    val mine = remember(app) { app.whole.scenes(app.owner) }
    Hint(if (app.isProject) "Glyphs you draw here go into the pack. Your own glyphs from Studio and the built-in ones can be used as well." else "Tap one to make it your own in Studio. The app's original stays as it is, and you can go back to it.")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app.isProject) Pill("+ New glyph", Modifier.fillMaxWidth(), primary = true) { nav.go(Routes.studioFor(app.owner, null)) }
        mine.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { s: Scene ->
                    Box(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().press(RoundedCornerShape(24.dp), GlypherColors.Card) { nav.go(Routes.studioEdit(s.id)) }.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ScenePreview(s, t, ctx, 104.dp)
                            Text(s.name, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (app.isProject) Text(AppIds.glyphOf(s.id).orEmpty(), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
                        }
                        if (app.isProject) Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { IconTap("Delete ${s.name}", { delete(s) }) { TrashIcon() } }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AboutPack(runtime: GlypherRuntime, app: ConnectedApp, nav: Navigator) {
    val confirm = rememberConfirmDelete()
    val context = LocalContext.current
    if (!app.isProject) {
        val version = remember(app.owner) {
            runCatching { context.packageManager.getPackageInfo(app.owner, 0).versionName }.getOrNull()
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(app.owner, 52, app.pack.name)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(app.pack.name.ifBlank { app.owner }, style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
                        listOfNotNull(app.pack.author.ifBlank { null }?.let { "By $it" }, version?.let { "Version $it" }).takeIf { it.isNotEmpty() }?.let {
                            Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                        }
                    }
                }
                if (app.pack.about.isNotBlank()) Text(app.pack.about, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                Text(
                    listOf(count(app.pack.events.size, "event"), count(app.pack.values.size, "value"), count(app.whole.glyphs.size, "glyph")).joinToString(" · "),
                    Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Faint,
                )
            }
            val links = listOfNotNull(
                app.pack.website.ifBlank { null }?.let { "Website" to it },
                app.pack.privacy.ifBlank { null }?.let { "Privacy policy" to it },
                app.pack.contact.ifBlank { null }?.let { c -> "Contact" to (if ('@' in c && !c.startsWith("mailto:") && !c.startsWith("http")) "mailto:$c" else c) },
            ).filter { (_, url) -> url.startsWith("https://") || url.startsWith("http://") || url.startsWith("mailto:") } // Nothing else is opened for a pack.
            if (links.isNotEmpty()) {
                SectionHeader("More")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    links.forEach { (name, url) -> Pill(name) { browse(context, url) } }
                }
            }
            SectionHeader("What it can do")
            Card {
                Text(
                    "It can show its events on the matrix and keep its values up to date, while you let it. It can't see your notifications, your other apps or anything else in Glypher.",
                    style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                )
                SelectionContainer { Text(app.owner, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Faint) }
            }
        }
        return
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Card {
            var name by remember(app.owner) { mutableStateOf(app.pack.name) }
            var about by remember(app.owner) { mutableStateOf(app.pack.about) }
            var author by remember(app.owner) { mutableStateOf(app.pack.author) }
            Field("App name", name) { v -> name = v; runtime.apps.editPack(app.owner) { it.copy(name = v.trim()) } }
            Field("What it shows", about) { v -> about = v; runtime.apps.editPack(app.owner) { it.copy(about = v.trim()) } }
            Field("Author", author) { v -> author = v; runtime.apps.editPack(app.owner) { it.copy(author = v.trim()) } }
            var website by remember(app.owner) { mutableStateOf(app.pack.website) }
            var privacy by remember(app.owner) { mutableStateOf(app.pack.privacy) }
            var contact by remember(app.owner) { mutableStateOf(app.pack.contact) }
            Field("Website", website) { v -> website = v; runtime.apps.editPack(app.owner) { it.copy(website = v.trim()) } }
            Field("Privacy policy", privacy) { v -> privacy = v; runtime.apps.editPack(app.owner) { it.copy(privacy = v.trim()) } }
            Field("Contact", contact) { v -> contact = v; runtime.apps.editPack(app.owner) { it.copy(contact = v.trim()) } }
        }
        SectionHeader("In your app")
        Card {
            val first = app.pack.events.firstOrNull()
            Text("Export this pack, put the file in your app as assets/app.glypher, add the library, and call:", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            SelectionContainer {
                Text(
                    "Glypher.connect(context)\n    .${if (first?.kind == AppEvent.Kind.STATE) "start" else "moment"}(\"${first?.id ?: "set_done"}\")",
                    Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.White,
                )
            }
            Pill("Open the guide") { browse(context, GUIDE) }
        }
        SectionHeader("From Tasker or a computer")
        Card {
            val e = app.pack.events.firstOrNull()
            Text("With “Tasker and similar” switched on, a broadcast plays an event. From a computer:", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            SelectionContainer {
                Text(
                    "adb shell am broadcast -a dev.glypher.action.${if (e?.kind == AppEvent.Kind.STATE) "START" else "MOMENT"} -n dev.glypher/dev.glypher.engine.connect.AutomationReceiver --es app ${app.owner} --es event ${e?.id ?: "set_done"}",
                    Modifier.padding(top = 14.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.White,
                )
            }
        }
        Pill("Delete project", Modifier.padding(top = 18.dp)) { confirm(app.pack.name, "Its events and glyphs go with it.") { nav.back(); runtime.apps.forget(app.owner) } }
    }
}
