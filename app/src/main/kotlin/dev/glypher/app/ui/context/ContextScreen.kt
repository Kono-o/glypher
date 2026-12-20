package dev.glypher.app.ui.context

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
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.Moment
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
import dev.glypher.app.ui.rememberDeleteLook
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.studio.PillRow
import dev.glypher.app.ui.theme.GlypherColors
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

private enum class MomentTab(val label: String) { LOOKS("Looks"), MINE("My looks"), WHO("Apps & people"), EFFECTS("Start & end"), RULE("Rule") }

internal val TURNS = listOf(
    "Every time" to Shuffle.EVERY_TIME, "15 min" to 15, "Hour" to Shuffle.HOURLY, "6 hours" to 360, "Day" to Shuffle.DAILY, "Week" to Shuffle.WEEKLY,
)

/**
 * One moment (Charging, Music, one of the user's rules…): a live preview of the whole sequence, and
 * below it the looks to choose from, who gets a different one, how it starts and ends, and when it applies.
 */
@Composable
fun ContextScreen(runtime: GlypherRuntime, key: String, nav: Navigator) {
    val scenes = LocalScenes.current
    val scope = rememberCoroutineScope()
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val moment = Moment.byKey(profile, key) ?: return Page("", nav::back) {}
    // Wait for both: rows added above a list that is already drawn would open it scrolled past them.
    if (profile == null || scenes.isEmpty()) return Page(moment.title, nav::back) {}
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())

    val byId = remember(scenes) { scenes.associateBy { it.id } }
    val action = profile?.let(moment::action)
    val on = profile?.let(moment::isOn) == true
    val shuffle = profile?.let(moment::shuffle)
    val selectedId = profile?.let(moment::sceneId)
    val selected = byId[selectedId]
    val intro = byId[action?.enterSceneId]
    val outro = byId[action?.exitSceneId].takeIf { moment.canHaveOutro }

    var slot by rememberSaveable { mutableStateOf(SequenceSlot.LOOP) }
    var tab by rememberSaveable { mutableStateOf(MomentTab.LOOKS) }
    /** Multi-select is on, even while fewer than two looks are ticked. */
    var taking by rememberSaveable(shuffle != null) { mutableStateOf(shuffle != null) }
    var livePhase by remember { mutableStateOf<Presenter.Phase?>(null) }
    val delete = rememberDeleteLook(runtime)

    fun save(f: (Profile) -> Profile) { profile?.let { active.save(f(it)) } }
    fun pick(id: String?) = when (slot) {
        SequenceSlot.INTRO -> save { p -> moment.updateAction(p) { it.copy(enterSceneId = id) } }
        SequenceSlot.OUTRO -> save { p -> moment.updateAction(p) { it.copy(exitSceneId = id) } }
        SequenceSlot.LOOP -> if (id == null) Unit else if (!taking) save { moment.choose(it, id) } else {
            val now = shuffle?.sceneIds ?: listOfNotNull(selectedId)
            val next = if (id in now) now - id else now + id
            // The last ticked look stays: a moment always has something to show.
            if (next.isNotEmpty()) save { p -> moment.setShuffle(p, Shuffle(next, shuffle?.everyMinutes ?: Shuffle.DAILY)) } else Unit
        }
    }
    val ticked = when (slot) {
        SequenceSlot.LOOP -> if (taking) shuffle?.sceneIds ?: listOfNotNull(selectedId) else listOfNotNull(selectedId)
        SequenceSlot.INTRO -> listOfNotNull(action?.enterSceneId)
        SequenceSlot.OUTRO -> listOfNotNull(action?.exitSceneId)
    }

    val choices = remember(scenes, tab, slot, key) {
        val stage = slot != SequenceSlot.LOOP
        val categories = if (stage) Moment.ONE_SHOTS + moment.category else moment.pickerCategories
        ordered(scenes.filter { if (tab == MomentTab.MINE) !BuiltInPresets.isBuiltIn(it.id) else BuiltInPresets.isBuiltIn(it.id) && (it.category in categories || moment.tag.isNotEmpty() && moment.tag in it.tags) }, moment.category, moment.tag)
    }
    val tabs = MomentTab.entries.filter {
        when (it) {
            MomentTab.LOOKS, MomentTab.MINE -> true
            MomentTab.WHO -> moment.knowsApp || moment.knowsPerson
            MomentTab.EFFECTS, MomentTab.RULE -> moment.hasSequence
        }
    }
    val whoLabel = if (moment.knowsApp && moment.knowsPerson) "Apps & people" else if (moment.knowsPerson) "People" else "Apps"

    Page(moment.title, nav::back, actions = {
        Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Enable ${moment.title}" }) {
            NothingSwitch(on, { enabled ->
                if (!enabled) slot = SequenceSlot.LOOP
                save { moment.setOn(it, enabled) }
            }, enabled = profile != null)
        }
    }, pinned = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(moment.blurb, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            // With looks taking turns, the preview walks through all of them.
            val rotation = shuffle?.sceneIds?.mapNotNull(byId::get).orEmpty()
            val showing = if (rotation.size > 1) rotation[(t / 4_000 % rotation.size).toInt()] else selected
            if (moment.hasSequence && action != null && on) {
                SequencePreview(
                    intro, showing, outro, action.transition.takeIf { it != Transition.AUTO } ?: settings.transition,
                    settings.transitionMs.toLong(), t, ctx, 144.dp, leave = action.exitTransition,
                ) { livePhase = it }
                SequenceStrip(intro, showing, outro, moment.canHaveOutro, slot, livePhase, t, ctx) {
                    slot = it
                    if (tab.ordinal > MomentTab.MINE.ordinal) tab = MomentTab.LOOKS
                }
            } else {
                ScenePreview(showing, t, ctx, 152.dp)
                Text(if (on) showing?.name.orEmpty() else "Off · Choose a look to turn on", style = MaterialTheme.typography.titleMedium)
            }
        }
        Choices(tabs.map { if (it == MomentTab.WHO) whoLabel else it.label }, tabs.indexOf(tab).coerceAtLeast(0)) { tab = tabs[it] }
    }, section = tab to slot) {
        when (tab) {
            MomentTab.WHO -> item("who") {
                VariantsPanel(runtime, moment, action?.variants.orEmpty()) { v -> save { p -> moment.updateAction(p) { it.copy(variants = v) } } }
            }
            MomentTab.EFFECTS -> item("effects") {
                SectionHeader("Starts with")
                TransitionPicker(action?.transition ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = settings.transition, to = selected) { kind ->
                    save { p -> moment.updateAction(p) { it.copy(transition = kind) } }
                }
                SectionHeader("Ends with")
                val clock = byId[profile?.idleSceneId]
                TransitionPicker(
                    action?.exitTransition ?: Transition.AUTO, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = settings.transition,
                    from = selected ?: clock, to = clock, autoLabel = "Next look's",
                ) { kind -> save { p -> moment.updateAction(p) { it.copy(exitTransition = kind) } } }
                Text(
                    "The end effect plays when this moment is over. If something more important cuts in, that look's own start effect is used.",
                    Modifier.padding(horizontal = 24.dp, vertical = 14.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                )
                Group(listOf { shape: Shape -> NavRow(shape, "Connections", "Different effects for particular neighbours") { nav.go(Routes.FLOW) } })
            }
            MomentTab.RULE -> item("rule") {
                profile?.let(moment::rule)?.let { rule ->
                    RulePanel(rule, moment.custom, { f -> save { moment.updateRule(it, f) } }) {
                        save { p -> p.copy(rules = p.rules.filterNot { it.id == rule.id }, routes = (p.routes - rule.id).mapValues { it.value - rule.id }.filterValues { it.isNotEmpty() }) }
                        nav.back()
                    }
                }
            }
            else -> {
                if (moment == GlyphContext.CLOCK) item("format") {
                    PaddedPills(listOf("12-hour" to ClockFormat.H12, "24-hour" to ClockFormat.H24, "Like the phone" to ClockFormat.SYSTEM), settings.clockFormat) { f ->
                        scope.launch { runtime.settings.update { it.copy(clockFormat = f) } }
                    }
                }
                if (slot == SequenceSlot.LOOP && on) item("turns") {
                    PaddedPills(listOf("One look" to false, "Take turns" to true), taking) { multi ->
                        taking = multi
                        if (!multi) save { moment.setShuffle(it, null) }
                    }
                    if (taking) {
                        val count = shuffle?.sceneIds?.size ?: 1
                        Text(
                            if (count < 2) "Tick two or more looks." else "$count looks, shuffled. Everyone gets a turn, never the same one twice in a row. Change every…",
                            Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                        )
                        if (count > 1) PaddedPills(TURNS, shuffle?.everyMinutes) { m -> save { p -> moment.setShuffle(p, shuffle?.copy(everyMinutes = m)) } }
                    }
                }
                if (slot != SequenceSlot.LOOP && on) item("none") {
                    Group(listOf { shape: Shape ->
                        RadioRow(shape, "None", if (slot == SequenceSlot.INTRO) "Start with the main look" else "Go straight to the next moment", ticked.isEmpty(), leading = {}) { pick(null) }
                    }, Modifier.padding(bottom = 6.dp))
                }
                if (tab == MomentTab.MINE) item("create") {
                    Group(listOf { shape: Shape ->
                        NavRow(shape, "Create a look", "Start from scratch in Studio") { nav.go(Routes.studioNew(if (slot == SequenceSlot.LOOP) moment.category else SceneCategory.SUCCESS)) }
                    }, Modifier.padding(bottom = 6.dp))
                }
                byId[ticked.lastOrNull()]?.takeIf { it in choices }?.let { current ->
                    item("edit") {
                        Group(listOf { shape: Shape ->
                            val preset = BuiltInPresets.isBuiltIn(current.id)
                            NavRow(shape, "${if (preset) "Remix" else "Edit"} “${current.name}”", if (preset) "Opens a copy you can take apart" else null) { nav.go(Routes.studioEdit(current.id)) }
                        }, Modifier.padding(bottom = 6.dp))
                    }
                }
                itemsIndexed(choices, key = { _, scene -> scene.id }) { index, scene ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                        RadioRow(
                            groupShape(index, choices.size), scene.name, scene.description, on && scene.id in ticked,
                            leading = { ScenePreview(scene, t, ctx, 58.dp) },
                            onDelete = if (BuiltInPresets.isBuiltIn(scene.id)) null else ({ delete(scene) }), multi = taking && slot == SequenceSlot.LOOP,
                        ) { pick(scene.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> PaddedPills(options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) =
    Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PillRow(options, selected, onSelect) }
