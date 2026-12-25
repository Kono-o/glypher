package dev.glypher.app.ui.context

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ChoiceRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.EffectPicker
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.RadioRow
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.SequencePreview
import dev.glypher.app.ui.SequenceSlot
import dev.glypher.app.ui.SequenceStrip
import dev.glypher.app.ui.TransitionPicker
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberDeleteGlyph
import dev.glypher.app.ui.rememberConfirmDelete
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.ConnectedEvent
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.Profile
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.Transition
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Presenter
import dev.glypher.data.ClockFormat
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

private enum class EventTab(val label: String) { GLYPHS("Glyphs"), MINE("My glyphs"), WHO("Apps & people"), EFFECTS("Effects"), RULE("Rule") }

internal val TURNS = listOf(
    "Every time" to Shuffle.EVERY_TIME, "Every 15 min" to 15, "Hourly" to Shuffle.HOURLY, "Every 6 hours" to 360, "Daily" to Shuffle.DAILY, "Weekly" to Shuffle.WEEKLY,
)

/**
 * One event (Charging, Music, one of the user's rules…): a live preview of the whole sequence, and
 * below it the glyphs to choose from, who gets a different one, how it starts and ends, and when it applies.
 */
@Composable
fun ContextScreen(runtime: GlypherRuntime, key: String, nav: Navigator) {
    val scenes = LocalScenes.current
    val scope = rememberCoroutineScope()
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val event = GlyphEvent.byKey(profile, key) ?: return Page("", nav::back) {}
    // Wait for both: rows added above a list that is already drawn would open it scrolled past them.
    if (profile == null || scenes.isEmpty()) return Page(event.title, nav::back) {}
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())

    val byId = remember(scenes) { scenes.associateBy { it.id } }
    val action = profile?.let(event::action)
    val on = profile?.let(event::isOn) == true
    val shuffle = profile?.let(event::shuffle)
    val selectedId = profile?.let(event::sceneId)
    val selected = byId[selectedId]
    val intro = byId[action?.enterSceneId]
    val outro = byId[action?.exitSceneId].takeIf { event.canHaveOutro }

    var slot by rememberSaveable { mutableStateOf(SequenceSlot.LOOP) }
    var tab by rememberSaveable { mutableStateOf(EventTab.GLYPHS) }
    /** The hand-over being chosen: 0 = intro → main, 1 = main → outro. */
    var linking by remember { mutableStateOf<Int?>(null) }
    /** Multi-select is on, even while fewer than two glyphs are ticked. */
    var taking by rememberSaveable(shuffle != null) { mutableStateOf(shuffle != null) }
    var livePhase by remember { mutableStateOf<Presenter.Phase?>(null) }
    val delete = rememberDeleteGlyph(runtime)
    val confirm = rememberConfirmDelete()

    fun save(f: (Profile) -> Profile) { profile?.let { active.save(f(it)) } }
    /** Only rules the user made can go; the built-in events can just be switched off. */
    fun deleteRule() {
        val rule = profile?.let(event::rule)?.takeIf { event.custom } ?: return
        confirm(event.title, null) {
            save { p -> p.copy(rules = p.rules.filterNot { it.id == rule.id }, routes = (p.routes - rule.id).mapValues { it.value - rule.id }.filterValues { it.isNotEmpty() }) }
            nav.back()
        }
    }
    fun pick(id: String?) = when (slot) {
        SequenceSlot.INTRO -> save { p -> event.updateAction(p) { it.copy(enterSceneId = id) } }
        SequenceSlot.OUTRO -> save { p -> event.updateAction(p) { it.copy(exitSceneId = id) } }
        SequenceSlot.LOOP -> if (id == null) Unit else if (!taking) save {
            val chosen = event.choose(it, id)
            // An app's icon drawn on top of the clock can't be read, so it takes the matrix over.
            if (id == IconIds.THEIRS) event.updateAction(chosen) { a -> a.copy(mode = DisplayMode.TAKEOVER) } else chosen
        } else {
            val now = shuffle?.sceneIds ?: listOfNotNull(selectedId)
            val next = if (id in now) now - id else now + id
            // The last ticked glyph stays: an event always has something to show.
            if (next.isNotEmpty()) save { p -> event.setShuffle(p, Shuffle(next, shuffle?.everyMinutes ?: if (event.repeats) Shuffle.EVERY_TIME else Shuffle.DAILY)) } else Unit
        }
    }
    val ticked = when (slot) {
        SequenceSlot.LOOP -> if (taking) shuffle?.sceneIds ?: listOfNotNull(selectedId) else listOfNotNull(selectedId)
        SequenceSlot.INTRO -> listOfNotNull(action?.enterSceneId)
        SequenceSlot.OUTRO -> listOfNotNull(action?.exitSceneId)
    }

    /** The connected app this event belongs to; its own glyphs are offered first. */
    val own = (event as? ConnectedEvent)?.owner
    val choices = remember(scenes, tab, slot, key) {
        val stage = slot != SequenceSlot.LOOP
        val categories = if (stage) GlyphEvent.ONE_SHOTS + event.category else event.pickerCategories
        ordered(scenes.filter { if (tab == EventTab.MINE) !AppIds.isReadOnly(it.id) else own != null && AppIds.ownerOf(it.id) == own || BuiltInPresets.isBuiltIn(it.id) && (it.category in categories || event.tag.isNotEmpty() && event.tag in it.tags) || tab != EventTab.MINE && event.knowsApp && it.id == IconIds.THEIRS }, event.category, event.tag)
            .sortedBy { own == null || AppIds.ownerOf(it.id) != own }.sortedByDescending { it.id == IconIds.THEIRS }
    }
    val tabs = EventTab.entries.filter {
        when (it) {
            EventTab.GLYPHS, EventTab.MINE -> true
            EventTab.WHO -> event.knowsApp || event.knowsPerson
            EventTab.EFFECTS, EventTab.RULE -> event.hasSequence
        }
    }
    val whoLabel = if (event.knowsApp && event.knowsPerson) "Apps & people" else if (event.knowsPerson) "People" else "Apps"

    Page(event.title, nav::back, actions = {
        if (event.custom) IconTap("Delete ${event.title}", ::deleteRule) { TrashIcon() }
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Enable ${event.title}" }) {
            NothingSwitch(on, { enabled ->
                if (!enabled) slot = SequenceSlot.LOOP
                save { event.setOn(it, enabled) }
            }, enabled = profile != null)
        }
    }, pinned = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            // With "Show which app" on, the glyph picked here is only the lead-in; say so where it is picked.
            val thenIcon = profile.appIcons && event.rule(profile)?.trigger == OnEvent(EventKey.NOTIFICATION)
            Text(if (thenIcon) "Then the sender's app icon (People & apps)." else event.blurb, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            // With glyphs taking turns, the preview walks through all of them.
            val rotation = shuffle?.sceneIds?.mapNotNull(byId::get).orEmpty()
            val showing = if (rotation.size > 1) rotation[(t / 4_000 % rotation.size).toInt()] else selected
            val onTop = action?.mode == DisplayMode.OVERLAY
            if (event.hasSequence && action != null && on && !onTop) {
                SequenceStrip(
                    intro, showing, outro, event.canHaveOutro, slot, livePhase, t, ctx, listOf(action.introHandover, action.outroHandover), { linking = it },
                    arrive = action.transition, leave = action.exitTransition, fallback = settings.transition, transitionMs = settings.transitionMs.toLong(),
                    preview = {
                        SequencePreview(
                            intro, showing, outro, action.transition.takeIf { it != Transition.AUTO } ?: settings.transition,
                            settings.transitionMs.toLong(), t, ctx, 144.dp, leave = action.exitTransition,
                            introHandover = action.introHandover, outroHandover = action.outroHandover,
                        ) { livePhase = it }
                    },
                ) {
                    slot = it
                    if (tab.ordinal > EventTab.MINE.ordinal) tab = EventTab.GLYPHS
                }
            } else if (on && onTop && showing != null) {
                // Played on top: drawn over the clock, the way it will look over whatever is showing.
                val under = byId[profile.idleSceneId]
                ScenePreview(if (under == null) showing else showing.copy(layers = under.layers + showing.layers), t, ctx, 152.dp)
                Text(showing.name, Modifier.padding(top = 8.dp), style = DotStyle.copy(fontSize = 19.sp))
            } else {
                ScenePreview(showing, t, ctx, 152.dp)
                Text(if (on) showing?.name.orEmpty() else "Off · Choose a glyph to turn on", Modifier.padding(top = 8.dp), style = if (on) DotStyle.copy(fontSize = 19.sp) else MaterialTheme.typography.titleMedium)
            }
            // Whether it takes the matrix over, transitioning in, or is drawn over what was already showing.
            if (event.hasSequence && action != null && on) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Transition in", selected = !onTop, fill = GlypherColors.Outline) { save { p -> event.updateAction(p) { it.copy(mode = DisplayMode.TAKEOVER) } } }
                Pill("Play on top", selected = onTop, fill = GlypherColors.Outline) {
                    slot = SequenceSlot.LOOP
                    save { p -> event.updateAction(p) { it.copy(mode = DisplayMode.OVERLAY) } }
                }
            }
        }
        Choices(tabs.map { if (it == EventTab.WHO) whoLabel else it.label }, tabs.indexOf(tab).coerceAtLeast(0)) { tab = tabs[it] }
    }, section = tab to slot) {
        when (tab) {
            EventTab.WHO -> item("who") {
                if (event.trigger == OnEvent(EventKey.NOTIFICATION) || event.trigger == WhileContext(ContextKey.CALL_RINGING)) {
                    Group(listOf { shape -> NavRow(shape, "People & apps", "Rules for several people, apps and words at once") { nav.go(Routes.PEOPLE) } }, Modifier.padding(vertical = 8.dp))
                }
                if (event.trigger == WhileContext(ContextKey.MEDIA_PLAYING)) MusicPlayersPanel(runtime, settings.mediaApps)
                VariantsPanel(runtime, event, action?.variants.orEmpty()) { v -> save { p -> event.updateAction(p) { it.copy(variants = v) } } }
            }
            EventTab.EFFECTS -> item("effects") {
                SectionHeader("Starts with")
                TransitionPicker(action?.transition ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = settings.transition, to = selected) { kind ->
                    save { p -> event.updateAction(p) { it.copy(transition = kind) } }
                }
                SectionHeader("Ends with")
                val clock = byId[profile?.idleSceneId]
                TransitionPicker(
                    action?.exitTransition ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = settings.transition,
                    from = selected ?: clock, to = clock, autoLabel = "Next glyph's",
                ) { kind -> save { p -> event.updateAction(p) { it.copy(exitTransition = kind) } } }
                SectionHeader("All the way through")
                EffectPicker(
                    action?.effects?.firstOrNull(), t, ctx, selected ?: BuiltInPresets.clock, includeDefault = true, isDefault = action?.effects == null, default = settings.effect,
                    onDefault = { save { p -> event.updateAction(p) { it.copy(effects = null) } } },
                ) { e -> save { p -> event.updateAction(p) { it.copy(effects = listOfNotNull(e)) } } }
                Text(
                    "The end effect plays when this event is over. If something more important cuts in, that glyph's own start effect is used.",
                    Modifier.padding(horizontal = 24.dp, vertical = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                )
                Group(listOf { shape: Shape -> NavRow(shape, "Connections", "Different effects for particular neighbours") { nav.go(Routes.FLOW) } })
            }
            EventTab.RULE -> item("rule") {
                profile?.let(event::rule)?.let { rule ->
                    RulePanel(rule, event.custom, { f -> save { event.updateRule(it, f) } }, ::deleteRule)
                }
            }
            else -> {
                // Everything there is to set about these glyphs, in one block above the list of them.
                item("settings") {
                    val rows = mutableListOf<@Composable (Shape) -> Unit>()
                    if (event == GlyphContext.CLOCK) rows += { shape ->
                        ChoiceRow(shape, "Time format", listOf("12-hour" to ClockFormat.H12, "24-hour" to ClockFormat.H24, "Auto" to ClockFormat.SYSTEM), settings.clockFormat) { f ->
                            scope.launch { runtime.settings.update { it.copy(clockFormat = f) } }
                        }
                    }
                    if (slot == SequenceSlot.LOOP && on) {
                        val count = shuffle?.sceneIds?.size ?: 1
                        rows += { shape ->
                            ToggleRow(
                                shape, "Take turns",
                                when {
                                    !taking -> if (event.repeats) "Play a different glyph every time" else "Swap between several glyphs"
                                    count < 2 -> "Tick two or more below"
                                    else -> "$count glyphs, shuffled, never the same twice in a row"
                                },
                                taking,
                            ) { multi ->
                                taking = multi
                                if (!multi) save { event.setShuffle(it, null) }
                            }
                        }
                        if (taking && count > 1) rows += { shape ->
                            ChoiceRow(shape, "A new one", TURNS, shuffle?.everyMinutes) { m -> save { p -> event.setShuffle(p, shuffle?.copy(everyMinutes = m)) } }
                        }
                        val made = choices.filter { event.tag.isNotEmpty() && event.tag in it.tags || event.tag.isEmpty() && it.category == event.category }.map { it.id }
                        if (taking && made.size > 1 && shuffle?.sceneIds?.containsAll(made) != true) rows += { shape ->
                            NavRow(shape, "Tick all ${made.size} made for this") {
                                save { p -> event.setShuffle(p, Shuffle((shuffle?.sceneIds.orEmpty() + made).distinct(), shuffle?.everyMinutes ?: if (event.repeats) Shuffle.EVERY_TIME else Shuffle.DAILY)) }
                            }
                        }
                    }
                    byId[ticked.lastOrNull()]?.takeIf { it in choices && !taking }?.let { current ->
                        val preset = AppIds.isReadOnly(current.id)
                        rows += { shape -> NavRow(shape, "${if (preset) "Remix" else "Edit"} “${current.name}”", if (preset) "Opens a copy you can take apart" else null) { nav.go(Routes.studioEdit(current.id)) } }
                    }
                    if (event is ConnectedEvent && slot == SequenceSlot.LOOP) {
                        val app = runtime.packs[event.owner]
                        val original = app?.whole?.let { p -> p.event(event.event)?.let { p.rule(event.owner, it) } }
                        if (app?.isProject == false && original != null && original.action != action) rows += { shape ->
                            NavRow(shape, "Back to ${app.pack.name}'s own", "Its glyph, transitions and timing for this event") { scope.launch { runtime.apps.reset(event.owner, event.event) } }
                        }
                    }
                    if (rows.isNotEmpty()) Group(rows, Modifier.padding(top = 4.dp, bottom = 14.dp))
                }
                if (slot != SequenceSlot.LOOP && on) item("none") {
                    Group(listOf { shape: Shape ->
                        RadioRow(shape, "None", if (slot == SequenceSlot.INTRO) "Start with the main glyph" else "Go straight to the next event", ticked.isEmpty(), leading = {}) { pick(null) }
                    }, Modifier.padding(bottom = 6.dp))
                }
                if (tab == EventTab.MINE) item("create") {
                    Group(listOf { shape: Shape ->
                        NavRow(shape, "Create a glyph", "Start from scratch in Studio") { nav.go(Routes.studioNew(if (slot == SequenceSlot.LOOP) event.category else SceneCategory.SUCCESS)) }
                    }, Modifier.padding(bottom = 6.dp))
                }
                itemsIndexed(choices, key = { _, scene -> scene.id }) { index, scene ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                        RadioRow(
                            groupShape(index, choices.size), scene.name, scene.description, on && scene.id in ticked,
                            leading = { ScenePreview(scene, t, ctx, 58.dp) },
                            onDelete = if (AppIds.isReadOnly(scene.id)) null else ({ delete(scene) }), multi = taking && slot == SequenceSlot.LOOP,
                        ) { pick(scene.id) }
                    }
                }
            }
        }
    }
    linking?.let { which ->
        val act = action
        FullDialog({ linking = null }) {
            Page(listOf("Intro to main", "Main to outro", "Coming in", "Going out")[which], { linking = null }) {
                if (which >= 2) item("edge") {
                    Text(
                        if (which == 2) "How it arrives over whatever was showing." else "How it hands back to whatever comes next.",
                        Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                    )
                    TransitionPicker(
                        (if (which == 2) act?.transition else act?.exitTransition) ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(),
                        includeDefault = true, defaultKind = settings.transition, to = selected,
                    ) { kind -> save { p -> event.updateAction(p) { if (which == 2) it.copy(transition = kind) else it.copy(exitTransition = kind) } } }
                } else item("pick") {
                    Text(
                        if (which == 0) "How the intro hands over to the main glyph. Default is a fade." else "How the main glyph hands over to the outro. Default is a quick fade.",
                        Modifier.padding(horizontal = 24.dp).padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                    )
                    TransitionPicker(
                        (if (which == 0) act?.introHandover else act?.outroHandover) ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(),
                        includeDefault = true, defaultKind = Transition.FADE,
                        from = if (which == 0) intro else selected, to = if (which == 0) selected else outro,
                    ) { kind -> save { p -> event.updateAction(p) { if (which == 0) it.copy(introHandover = kind) else it.copy(outroHandover = kind) } } }
                }
            }
        }
    }
}
