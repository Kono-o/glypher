package dev.glypher.app.ui.home

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import dev.glypher.app.heroMatrix
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.*
import dev.glypher.app.ui.connect.AppIcon
import dev.glypher.app.ui.connect.AskSheet
import dev.glypher.app.ui.people.rememberAppFace
import dev.glypher.core.model.AppIds
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.update.UpdateState
import dev.glypher.app.update.Updater
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Shuffle
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Presenter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import dev.glypher.core.render.Transitions
import dev.glypher.data.GlypherSettings
import dev.glypher.core.model.ConnectedApp
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(runtime: GlypherRuntime, nav: Navigator) {
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val scenes = LocalScenes.current
    val active = rememberActiveProfile(runtime)
    val confirm = rememberConfirmDelete()
    val profile = active.profile
    val sceneById = remember(scenes) { scenes.associateBy { it.id } }

    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val filters = listOf<Pair<String, (GlyphEvent) -> Boolean>>("All" to { _ -> true }, "Off" to { e -> profile?.let(e::isOn) != true }) +
        EventGroup.entries.filter { g -> g != EventGroup.APPS && (g != EventGroup.YOURS || GlyphEvent.all(profile).any { it.group == g }) }.map { g -> g.title to { e: GlyphEvent -> e.group == g } }
    // Events of connected apps live behind the app's icon; here they only turn up when searched for.
    val shown = GlyphEvent.all(profile).filter { it.group != EventGroup.APPS || query.isNotBlank() }.filter { e ->
        (filters.getOrNull(filter) ?: filters[0]).second(e) &&
            listOf(e.title, e.blurb, sceneById[profile?.let(e::sceneId)]?.name.orEmpty()).any { it.contains(query.trim(), true) }
    }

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
            Hero(runtime, nav, settings, profile, sceneById)
        }
        item("update") {
            val update by Updater.get(LocalContext.current).state.collectAsStateWithLifecycle()
            val release = (update as? UpdateState.Available)?.release ?: (update as? UpdateState.Ready)?.release
            if (release != null) Group(listOf { shape ->
                NavRow(shape, "Glypher ${release.version} is out", if (update is UpdateState.Ready) "Downloaded and ready to install" else "See what's new", trailing = if (update is UpdateState.Ready) "Install" else null) { nav.go(Routes.UPDATE) }
            }, Modifier.padding(top = 8.dp))
        }
        item("flow") {
            val on = profile?.who.orEmpty().filter { it.enabled && it.isReady }
            val ctx = rememberPreviewContext(runtime)
            val t = rememberPreviewTime()
            Row(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("People & apps", if (on.isEmpty()) "Their own glyph" else "${on.size} ${if (on.size == 1) "rule" else "rules"} on", Modifier.weight(1f), { nav.go(Routes.PEOPLE) }) {
                    ScenePreview(sceneById[on.firstNotNullOfOrNull { it.messageSceneId } ?: "builtin.portrait.faces.happy"], t, ctx, 40.dp)
                }
                Tile("Flow", "Glyph to glyph", Modifier.weight(1f), { nav.go(Routes.FLOW) }) {
                    // One glyph handing over to the next, the way Flow draws it.
                    val pair = listOfNotNull(sceneById[profile?.idleSceneId], BuiltInPresets.charging)
                    ScenePreview(pair[(t / 2_400 % pair.size).toInt()], t, ctx, 40.dp)
                }
            }
        }
        item("events") {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Events", style = MaterialTheme.typography.headlineSmall)
                Text("${shown.size}", Modifier.padding(start = 10.dp).weight(1f), style = DotStyle.copy(fontSize = 17.sp), color = GlypherColors.Muted)
                // Search folds away until it's wanted, so the events themselves show on opening.
                RoundButton(if (searching) "Close search" else "Search events", searching, { searching = !searching; if (!searching) query = "" }) {
                    SearchIcon(if (searching) GlypherColors.Black else GlypherColors.White)
                }
                Spacer(Modifier.width(8.dp))
                RoundButton("New rule", false, { nav.go(Routes.NEW_RULE) }) { Text("+", style = MaterialTheme.typography.titleLarge, color = GlypherColors.White) }
            }
            if (searching || query.isNotEmpty()) Box(Modifier.padding(top = 6.dp)) { SearchField("Search events or glyphs", query) { query = it } }
            Chips(filters.map { it.first }, filter.coerceAtMost(filters.lastIndex)) { filter = it }
        }
        item("connected") {
            val apps by runtime.packs.apps.collectAsStateWithLifecycle()
            val mine = apps.values.filter { it.access != ConnectedApp.Access.DENIED }.sortedBy { it.access != ConnectedApp.Access.ASK }
            if (mine.isNotEmpty() && filter == 0 && query.isBlank()) ConnectedApps(runtime, mine, nav)
        }
        if (shown.isEmpty()) item("none") { Text("Nothing here. Try another filter.", Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = GlypherColors.Muted) }
        shown.groupBy { it.group }.toSortedMap().forEach { (group, events) ->
            if (filter <= 1) item("group.$group") { SectionHeader(group.title) }
            itemsIndexed(events, key = { _, e -> e.key }) { i, e ->
                val on = profile?.let(e::isOn) == true
                val scene = sceneById[profile?.let(e::sceneId)]
                val turns = profile?.let(e::shuffle)
                val about = when {
                    !on -> e.blurb
                    turns != null -> if (turns.everyMinutes == Shuffle.EVERY_TIME) "${turns.sceneIds.size} glyphs, a new one each time" else "${turns.sceneIds.size} glyphs taking turns"
                    else -> scene?.name ?: "Choose a glyph"
                }
                Box(Modifier.animateItem().padding(horizontal = 16.dp, vertical = 1.5.dp)) {
                    EventRow(
                        groupShape(i, events.size), e.title, about, on, { v -> profile?.let { active.save(e.setOn(it, v)) } },
                        leading = { EventPreview(turns?.let { rememberDeck(it, sceneById, on) } ?: scene, on, rememberPreviewContext(runtime), 54.dp) },
                        // Rules the user made can be deleted from here with a long press; built-in events only switch off.
                        onLongClick = if (!e.custom) null else ({
                            confirm(e.title, null) {
                                profile?.let(e::rule)?.let { rule ->
                                    profile.let { p -> active.save(p.copy(rules = p.rules.filterNot { it.id == rule.id }, routes = (p.routes - rule.id).mapValues { it.value - rule.id }.filterValues { it.isNotEmpty() })) }
                                }
                            }
                        }),
                    ) { nav.go(Routes.context(e)) }
                }
            }
        }
    }
}

/** With glyphs taking turns, the row shows each of them for a few seconds. */
@Composable
private fun rememberDeck(turns: Shuffle, scenes: Map<String, Scene>, on: Boolean): Scene? {
    val ids = turns.sceneIds
    if (ids.isEmpty()) return null
    var at by rememberSaveable { mutableIntStateOf(0) }
    if (on) LaunchedEffect(ids) { while (true) { delay(3_200); at++ } }
    return scenes[ids[at % ids.size]]
}

/** What the matrix shows right now, and why. The only part of Home that follows every frame. */
@Composable
private fun Hero(runtime: GlypherRuntime, nav: Navigator, settings: GlypherSettings, profile: Profile?, sceneById: Map<String, Scene>) {
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(GlypherColors.Card, RoundedCornerShape(32.dp))
            .padding(top = 12.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val live = settings.enabled && toyBound && director.outputAllowed
        // The badge sits in the corner of the dial's box rather than on a row of its own.
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true), verticalAlignment = Alignment.CenterVertically) {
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
            Modifier.fillMaxWidth().height(176.dp).drawBehind {
                val step = 9.dp.toPx()
                val r = 80.dp.toPx()
                for (i in 1..(size.width / step / 2).toInt()) for (j in -8..8) {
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
        ) { MatrixView(
            director.frame,
            Modifier.size(138.dp).onGloballyPositioned { heroMatrix = it.boundsInWindow().run { android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt()) } },
            "Current Glyph Matrix",
        ) }
        val p = director.presentation
        val showing = (p.sceneId ?: director.decision?.base?.sceneId)?.let { sceneById[it]?.name }
        // State-machine readout in the dot-matrix face: EVENT · STAGE, or the hand-over under way.
        val event = when (p.key) {
            null -> null
            "idle" -> GlyphContext.CLOCK.title
            else -> GlyphContext.entries.firstOrNull { it.ruleId == p.key }?.title
                ?: profile?.expanded()?.rules?.firstOrNull { it.id == p.key }?.name
        }
        val stage = when (p.phase) {
            Presenter.Phase.ENTER -> "Intro"
            Presenter.Phase.EXIT -> "Outro"
            else -> null
        }
        val readout = listOfNotNull(event, stage, p.transition?.let { Transitions.label(it) }).joinToString("  ·  ")
        // Whose event it is, when it is another app's: one that is connected, or the delivery or download in progress.
        val connected = p.key?.let(AppIds::ownerOfRule)
        val snapshot by runtime.hub.snapshot.collectAsStateWithLifecycle()
        val source = connected ?: snapshot.values["progress.app"].takeIf { p.key == GlyphContext.PROGRESS.ruleId }
        Row(
            Modifier.padding(top = 6.dp).then(if (connected != null) Modifier.press(CircleShape, GlypherColors.Card) { nav.go(Routes.app(connected)) } else Modifier).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (source != null) {
                val name = rememberAppFace(source)?.name ?: ConnectedEvent.names[source].orEmpty()
                Box(Modifier.semantics { contentDescription = "Shown by $name" }) { AppIcon(source, 18, name) }
                Spacer(Modifier.width(8.dp))
            }
            Text(readout.uppercase().ifBlank { " " }, style = DotStyle.copy(fontSize = 16.sp), color = GlypherColors.Muted)
        }
        Text(
            when {
                !settings.enabled -> "Glypher is off"
                profile == null || sceneById.isEmpty() -> "Loading glyphs…"
                showing == null -> "No active glyph"
                else -> showing
            },
            style = MaterialTheme.typography.titleLarge,
            color = GlypherColors.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp),
        )
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (toyBound) "Hub" else "Set up Glyph", Modifier.weight(1f), primary = true) { nav.tab(Routes.HUB) }
            Pill("Simulator", Modifier.weight(1f), fill = GlypherColors.Outline) {
                nav.go(Routes.SIMULATOR)
            }
        }
    }
}

/** A square-ish card on Home that opens a page: a little live picture, a name and one line. */
@Composable
private fun Tile(title: String, caption: String, modifier: Modifier, onClick: () -> Unit, picture: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxHeight().press(RoundedCornerShape(24.dp), GlypherColors.Card, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Row(content = picture) }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = GlypherColors.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** The apps that plug into Glypher, as their icons. Each opens its own events and glyphs; a red dot waits for an OK. */
@Composable
private fun ConnectedApps(runtime: GlypherRuntime, apps: List<ConnectedApp>, nav: Navigator) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { owner -> AskSheet(runtime, owner) { allowed -> asking = null; if (allowed == true) nav.go(Routes.app(owner)) } }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("Connected apps", Modifier.padding(start = 24.dp, end = 12.dp))
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(end = 18.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            apps.forEach { app ->
                val waiting = app.access == ConnectedApp.Access.ASK
                val name = app.pack.name.ifBlank { app.owner }
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.matchParentSize().press(CircleShape, GlypherColors.Black) { if (waiting) asking = app.owner else nav.go(Routes.app(app.owner)) }
                            .semantics { contentDescription = if (waiting) "$name, waiting for your OK" else name },
                        contentAlignment = Alignment.Center,
                    ) { AppIcon(app.owner, 28, name) }
                    // Beside the pressable circle, not in it, so it isn't cut off; the black rim lifts it off the icon.
                    if (waiting) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(11.dp).background(GlypherColors.Black, CircleShape).padding(2.dp).background(GlypherColors.Red, CircleShape))
                }
            }
        }
    }
}

/** Event filters as small pills: the chosen one white, the rest quiet. */
@Composable
private fun Chips(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.press(CircleShape, if (on) GlypherColors.White else GlypherColors.Card, if (on) GlypherColors.White else GlypherColors.CardPressed) { select(i) }
                    .heightIn(min = 40.dp).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) GlypherColors.Black else GlypherColors.Muted, maxLines = 1)
            }
        }
    }
}

/** A round 44 dp button for the Events header, the same size whatever it holds. */
@Composable
private fun RoundButton(description: String, on: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).press(CircleShape, if (on) GlypherColors.White else GlypherColors.Card, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { icon() }
}
