package dev.glypher.app.ui.flow
import androidx.compose.animation.core.animateFloat

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.TrashIcon

import androidx.compose.runtime.CompositionLocalProvider
import dev.glypher.app.ui.LocalPillFill
import dev.glypher.app.ui.Tiles
import dev.glypher.app.ui.Deed
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.PageHeader
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.TransitionPicker
import dev.glypher.app.ui.TransitionPreview
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.simulator.setSimulated
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.ConnectedEvent
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.OnApp
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.WhileApp
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WhileContext
import dev.glypher.core.render.RenderContext
import dev.glypher.core.render.Transitions
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime

private val CELL_H = 176.dp
/** Room for the chips above the first row, and for a two-line name under the last. */
private val TOP = 10.dp
private val LABEL = 58.dp
private val BUBBLE = 70.dp
private val CHIP = 36.dp

/** What the sheet at the bottom is about. */
private sealed interface Focus {
    data class One(val key: String) : Focus
    data class Link(val from: String, val to: String) : Focus
}

/**
 * How glyphs lead into each other, told as small stories: a call, charging up, pairing a device.
 * Arrows show what follows what, and the little matrix on each arrow plays the effect in between.
 */
@Composable
fun FlowScreen(runtime: GlypherRuntime, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(GlypherColors.Black)) {
        PageHeader("Flow", nav::back) { Pill("Simulator") { nav.go(Routes.SIMULATOR) } }
        Choices(listOf("Connections", "Priority", "Style"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            val profile = active.profile ?: return@Box
            when (tab) {
                0 -> Connections(runtime, profile, active.save, nav)
                1 -> OrderList(runtime, profile, active.save, nav)
                else -> dev.glypher.app.ui.hub.DefaultStyle(runtime)
            }
        }
    }
}

/** Everything the small diagrams need to draw themselves. */
private class FlowView(
    val profile: Profile, val scenes: Map<String, Scene>, val t: Long, val ctx: RenderContext, val settings: GlypherSettings,
    val live: String?, val overlays: List<String>, val moving: Pair<String, String>?, val recent: List<Pair<String, String>>, val open: (Focus) -> Unit,
) {
    fun rule(key: String): Rule? = profile.rules.firstOrNull { it.id == key }
    fun title(key: String) = if (key == Profile.IDLE_KEY) "Idle" else rule(key)?.let { GlyphEvent.of(profile, it)?.title ?: it.name } ?: key
    fun scene(key: String): Scene? = scenes[if (key == Profile.IDLE_KEY) profile.idleSceneId else rule(key)?.action?.sceneId]
    fun on(key: String) = if (key == Profile.IDLE_KEY) profile.idleSceneId != null else rule(key)?.enabled == true
    fun lit(key: String) = key == live || key in overlays
    fun effect(from: String, to: String) = Stories.effect(profile, from, to, settings.transition)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Connections(runtime: GlypherRuntime, profile: Profile, save: (Profile) -> Unit, nav: Navigator) {
    val scenes = LocalScenes.current
    val byId = remember(scenes) { scenes.associateBy { it.id } }
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    var focus by remember { mutableStateOf<Focus?>(null) }

    // The last few changes that really happened stay marked in red.
    val showing = director.presentation.key
    val recent = remember { mutableStateListOf<Pair<String, String>>() }
    var previous by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showing) {
        val from = previous
        if (from != null && showing != null && from != showing) {
            recent.add(0, from to showing)
            while (recent.size > 3) recent.removeAt(recent.lastIndex)
        }
        if (showing != null) previous = showing
    }
    val moving = director.presentation.let { p -> p.fromKey?.let { f -> p.key?.let { f to it } } }
    val view = FlowView(
        profile, byId, rememberPreviewTime(), rememberPreviewContext(runtime), settings, showing,
        director.decision?.overlays.orEmpty().mapNotNull { it.ruleId }, moving, recent.toList(),
    ) { focus = it }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 36.dp)) {
        val extra = Stories.extraLinks(profile).filter { (a, b) -> Stories.handsOver(profile, a) && Stories.handsOver(profile, b) }
        if (extra.isNotEmpty()) item("yours") { StoryCard("Your connections") { Column { extra.forEach { (a, b) -> LinkRow(view, a, b) } } } }
        items(Stories.ALL, key = { it.title }) { story -> StoryCard(story.title) { StoryGraph(view, story) } }
        val rest = Stories.rest(profile)
        if (rest.isNotEmpty()) item("rest") {
            StoryCard("Any time") {
                rest.chunked(Stories.COLUMNS).forEach { row ->
                    Row(Modifier.padding(top = 14.dp)) {
                        row.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { StopView(view, it.id) } }
                        repeat(Stories.COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    focus?.let { f ->
        ModalBottomSheet(
            onDismissRequest = { focus = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GlypherColors.Card, dragHandle = { BottomSheetDefaults.DragHandle(color = GlypherColors.Faint) },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                when (f) {
                    is Focus.Link -> LinkSheet(view, f, save) { focus = null }
                    is Focus.One -> StopSheet(runtime, view, f.key, save) { route -> focus = null; nav.go(route) }
                }
            }
        }
    }
}

@Composable
private fun StoryCard(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(GlypherColors.Card).padding(horizontal = 14.dp, vertical = 18.dp)) {
        Text(title, Modifier.padding(start = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
        content()
    }
}

/** Events on a three-column grid, joined by arrows with the hand-over playing on each. */
@Composable
private fun StoryGraph(view: FlowView, story: Story) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(CELL_H * (story.rows - 1) + TOP + BUBBLE + LABEL)) {
        val cell = maxWidth / Stories.COLUMNS
        val at = story.stops.associateBy { it.key }
        // A spark drifts along every arrow, slowly, so the direction of flow reads at a glance.
        val drift by androidx.compose.animation.core.rememberInfiniteTransition(label = "flow").animateFloat(
            0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2200, easing = androidx.compose.animation.core.LinearEasing)), label = "drift",
        )
        Canvas(Modifier.fillMaxSize()) {
            fun centre(s: Stop) = Offset((cell * s.col + cell / 2).toPx(), (TOP + CELL_H * s.row + BUBBLE / 2).toPx())
            story.links.forEach { (from, to) ->
                val a = centre(at.getValue(from))
                val b = centre(at.getValue(to))
                val color = linkColor(view, from, to)
                val r = BUBBLE.toPx() / 2 + 5.dp.toPx()
                val down = a.x == b.x
                // Below the label, however tall it is.
                val below = r + (if (view.on(from)) 42.dp else 56.dp).toPx()
                // Straight when in line; otherwise along the row, then a rounded turn.
                val start: Offset
                val end: Offset
                val path = Path()
                if (down) {
                    // Leave below the label, arrive above the next picture.
                    start = Offset(a.x, a.y + below)
                    end = Offset(b.x, b.y - r)
                    path.moveTo(start.x, start.y); path.lineTo(end.x, end.y)
                } else if (a.y == b.y) {
                    val dir = if (b.x > a.x) 1 else -1
                    start = Offset(a.x + r * dir, a.y)
                    end = Offset(b.x - r * dir, b.y)
                    path.moveTo(start.x, start.y); path.lineTo(end.x, end.y)
                } else {
                    val dir = if (b.x > a.x) 1 else -1
                    start = Offset(a.x + 24.dp.toPx() * dir, a.y + below)
                    end = Offset(b.x - r * dir, b.y)
                    path.moveTo(start.x, start.y)
                    path.quadraticTo(start.x, end.y, start.x + 22.dp.toPx() * dir, end.y)
                    path.lineTo(end.x, end.y)
                }
                val w = if (color == GlypherColors.Red) 3.dp.toPx() else 2.dp.toPx()
                drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round))
                val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
                val fade = if (drift < 0.2f) drift / 0.2f else if (drift > 0.8f) (1 - drift) / 0.2f else 1f
                drawCircle(GlypherColors.White.copy(alpha = fade * if (color == GlypherColors.Faint) 0.5f else 1f), w * 1.6f, measure.getPosition(measure.length * drift))
                val h = 6.dp.toPx()
                if (down) {
                    drawLine(color, end, end + Offset(-h, -h), w, StrokeCap.Round); drawLine(color, end, end + Offset(h, -h), w, StrokeCap.Round)
                } else {
                    val dir = if (b.x > a.x) 1 else -1
                    drawLine(color, end, end + Offset(-h * dir, -h), w, StrokeCap.Round); drawLine(color, end, end + Offset(-h * dir, h), w, StrokeCap.Round)
                }
            }
        }
        story.stops.forEach { s -> Box(Modifier.offset(cell * s.col, TOP + CELL_H * s.row).width(cell), contentAlignment = Alignment.TopCenter) { StopView(view, s.key) } }
        story.links.forEach { (from, to) ->
            val a = at.getValue(from)
            val b = at.getValue(to)
            // Beside the arrow, never on it: above a level one, to the right of a falling one.
            val x = if (a.col == b.col) cell * a.col + cell / 2 + CHIP / 2 + 8.dp else cell * (a.col + b.col + 1) / 2
            val y = TOP + if (a.col == b.col) CELL_H * b.row - 24.dp else CELL_H * b.row + BUBBLE / 2 - CHIP / 2 - 7.dp
            EffectChip(view, from, to, Modifier.offset(x - CHIP / 2, y - CHIP / 2))
        }
    }
}

private fun linkColor(view: FlowView, from: String, to: String): Color = when {
    view.moving == from to to || from to to in view.recent -> GlypherColors.Red
    !view.on(from) || !view.on(to) -> GlypherColors.Outline
    view.profile.route(from, to) != null -> GlypherColors.White
    else -> Color(0xFF6A6A6A)
}

/** A tiny matrix playing the hand-over between two glyphs. */
@Composable
private fun EffectChip(view: FlowView, from: String, to: String, modifier: Modifier = Modifier) {
    val kind = view.effect(from, to)
    Box(
        modifier.size(CHIP).clip(CircleShape).background(GlypherColors.Black)
            .border(if (view.profile.route(from, to) != null) 2.dp else 1.dp, linkColor(view, from, to), CircleShape)
            .clickable(onClickLabel = "Change effect") { view.open(Focus.Link(from, to)) }
            .semantics { contentDescription = "${view.title(from)} to ${view.title(to)}: ${Transitions.label(kind)}" },
        contentAlignment = Alignment.Center,
    ) { TransitionPreview(kind, view.t, view.ctx, view.settings.transitionMs.toLong(), CHIP - 6.dp, view.scene(from), view.scene(to)) }
}

@Composable
private fun StopView(view: FlowView, key: String) {
    val on = view.on(key)
    val lit = view.lit(key)
    Column(
        Modifier.width(96.dp).clickable(onClickLabel = "Open") { view.open(Focus.One(key)) }.graphicsLayer { alpha = if (on || lit) 1f else 0.45f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(BUBBLE).clip(CircleShape).background(GlypherColors.Black).border(if (lit) 2.5.dp else 1.dp, if (lit) GlypherColors.Red else GlypherColors.Outline, CircleShape), contentAlignment = Alignment.Center) {
            ScenePreview(view.scene(key), view.t, view.ctx, BUBBLE - 6.dp)
        }
        Text(view.title(key), Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, color = GlypherColors.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!on) Text("OFF", style = MaterialTheme.typography.labelSmall, color = GlypherColors.Muted)
    }
}

/** One connection on a line of its own: glyph, effect, glyph. */
@Composable
private fun LinkRow(view: FlowView, from: String, to: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { StopView(view, from) }
        Box(Modifier.weight(1f).height(BUBBLE), contentAlignment = Alignment.Center) {
            dev.glypher.app.ui.FlowArrow(linkColor(view, from, to), Modifier.fillMaxWidth().height(14.dp))
            EffectChip(view, from, to, Modifier.offset(y = -(CHIP / 2 + 7.dp)))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { StopView(view, to) }
    }
}

// ---------------------------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------------------------

@Composable
private fun LinkSheet(view: FlowView, link: Focus.Link, save: (Profile) -> Unit, close: () -> Unit) {
    val (from, to) = link
    val profile = view.profile
    val own = profile.route(from, to) ?: Transition.AUTO
    val fallback = Stories.effect(profile.withRoute(from, to, null), from, to, view.settings.transition)
    val both = profile.route(to, from) == own && own != Transition.AUTO
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(GlypherColors.Black), contentAlignment = Alignment.Center) {
            TransitionPreview(if (own == Transition.AUTO) fallback else own, view.t, view.ctx, view.settings.transitionMs.toLong(), 70.dp, view.scene(from), view.scene(to))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(view.title(from).uppercase() + "  →  " + view.title(to).uppercase(), style = DotStyle.copy(fontSize = 13.sp, letterSpacing = 0.5.sp), color = GlypherColors.Muted, maxLines = 2)
            Text(Transitions.label(if (own == Transition.AUTO) fallback else own), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.headlineSmall, color = GlypherColors.White)
        }
        if (own != Transition.AUTO) IconTap("Remove", { save(profile.withRoute(from, to, null)); close() }) { TrashIcon() }
    }
    TransitionPicker(own, view.t, view.ctx, view.settings.transitionMs.toLong(), includeDefault = true, defaultKind = fallback, from = view.scene(from), to = view.scene(to)) {
        save(profile.withRoute(from, to, it).let { p -> if (both) p.withRoute(to, from, it) else p })
    }
    Box(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 8.dp)) {
        Group(listOf { shape -> ToggleRow(shape, "Both ways", checked = both, enabled = own != Transition.AUTO) { on -> save(profile.withRoute(to, from, if (on) own else null)) } })
    }
}

@Composable
private fun StopSheet(runtime: GlypherRuntime, view: FlowView, key: String, save: (Profile) -> Unit, go: (String) -> Unit) {
    val profile = view.profile
    val rule = view.rule(key)
    val event = if (rule == null) GlyphContext.CLOCK else GlyphEvent.of(profile, rule)
    /** +1 = choosing what comes before, -1 = what comes after. */
    var adding by remember(key) { mutableIntStateOf(0) }
    val overrides by runtime.hub.simulatorOverrides.collectAsStateWithLifecycle()

    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        ScenePreview(view.scene(key), view.t, view.ctx, 84.dp)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(view.title(key), style = MaterialTheme.typography.headlineSmall, color = GlypherColors.White)
            Text(view.scene(key)?.name ?: "No glyph", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
        }
        if (rule != null) NothingSwitch(rule.enabled, { on -> save(profile.setEnabled(rule.id, on)) })
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (event != null) Pill("Change glyph", primary = true) { go(Routes.context(event)) }
        when (val trigger = rule?.trigger) {
            is WhileContext -> (overrides[trigger.context] == true).let { on -> Pill(if (on) "Stop test" else "Try it", selected = on, fill = GlypherColors.Outline) { runtime.setSimulated(trigger.context, !on) } }
            is WhileApp, is OnApp -> if (event is ConnectedEvent) {
                val going by runtime.hub.snapshot.collectAsStateWithLifecycle()
                val on = AppIds.state(event.owner, event.event) in going.apps
                Pill(if (on) "Stop test" else "Try it", selected = on, fill = GlypherColors.Outline) { runtime.apps.tryOut(event.owner, event.event) }
            }
            is OnEvent -> Pill("Try it", fill = GlypherColors.Outline) { runtime.hub.emitNow { dev.glypher.core.rules.ContextEvent(trigger.event, it, sourcePackage = "simulator") } }
            else -> Unit
        }
    }
    if (rule != null) {
        val rank = profile.rules.indexOf(rule)
        SectionHeader("If several happen at once")
        Text(
            "${if (rank == 0) "Nothing covers this." else "Covered by ${view.title(profile.rules[rank - 1].id)}${if (rank > 1) " and ${rank - 1} more" else ""}."} " +
                if (rank < profile.rules.lastIndex) "Covers ${view.title(profile.rules[rank + 1].id)}${if (rank < profile.rules.lastIndex - 1) " and everything after it" else ""}." else "Covers only the clock.",
            Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
        )
        CompositionLocalProvider(LocalPillFill provides GlypherColors.Outline) {
            Tiles(
                listOf(
                    Deed("More important", rank > 0) { save(profile.moveRule(rule.id, rank - 1)) },
                    Deed("Less important", rank < profile.rules.lastIndex) { save(profile.moveRule(rule.id, rank + 1)) },
                ),
                2, Modifier.padding(horizontal = 16.dp),
            )
        }
    }
    if (!Stories.handsOver(profile, key)) {
        Text("Plays on top of whatever is showing, so it has no connections.", Modifier.padding(horizontal = 24.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
        return
    }
    val told = Stories.ALL.flatMap { it.links } + Stories.extraLinks(profile)
    if (adding == 0) {
        for (before in listOf(true, false)) {
            SectionHeader(if (before) "Comes after" else "Leads to")
            told.distinct().filter { if (before) it.second == key else it.first == key }.forEach { (a, b) -> LinkRow(view, a, b) }
            Pill(if (before) "+ Connect from another glyph" else "+ Connect to another glyph", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), fill = GlypherColors.Outline) { adding = if (before) 1 else -1 }
        }
    } else {
        SectionHeader(if (adding > 0) "Comes after which one?" else "Leads to which one?")
        val others = (profile.rules.filter { Stories.handsOver(profile, it.id) }.map { it.id } + Profile.IDLE_KEY).filter { it != key }
        Group(
            others.map { other ->
                { shape: Shape ->
                    Row(
                        Modifier.fillMaxWidth().press(shape, GlypherColors.Outline) { view.open(if (adding > 0) Focus.Link(other, key) else Focus.Link(key, other)) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScenePreview(view.scene(other), view.t, view.ctx, 44.dp)
                        Text(view.title(other), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                    }
                }
            },
        )
    }
}

/** Moves the rule with [id] to sit at [to] in the priority order. */
internal fun Profile.moveRule(id: String, to: Int): Profile {
    val rule = rules.firstOrNull { it.id == id } ?: return this
    val rest = rules - rule
    val at = to.coerceIn(0, rest.size)
    return copy(rules = rest.take(at) + rule + rest.drop(at))
}

internal fun Profile.setEnabled(id: String, on: Boolean): Profile =
    copy(rules = rules.map { if (it.id == id) it.copy(enabled = on) else it })
