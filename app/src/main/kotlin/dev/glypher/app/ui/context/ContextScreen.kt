package dev.glypher.app.ui.context

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.glypher.app.ui.SequencePreview
import dev.glypher.app.ui.SequenceSlot
import dev.glypher.app.ui.SequenceStrip
import dev.glypher.app.ui.TransitionPicker
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Presenter
import dev.glypher.data.GlypherSettings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.RadioRow
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.engine.GlypherRuntime

/**
 * One moment (Charging, Music, …): an on/off switch, a large live preview of the chosen look,
 * and every look for this moment as a toy-picker style list with live thumbnails.
 */
@Composable
fun ContextScreen(runtime: GlypherRuntime, context: GlyphContext, nav: Navigator) {
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)

    // This moment's own presets first, then related ones (one-shots can borrow any success,
    // failure or alert look), then everything the user made in Studio.
    val order = BuiltInPresets.scenes.map { it.id }
    val presets = scenes.filter { BuiltInPresets.isBuiltIn(it.id) && it.category in context.pickerCategories }
        .sortedWith(compareBy({ it.category != context.category }, { order.indexOf(it.id) }))
    val yours = scenes.filter { !BuiltInPresets.isBuiltIn(it.id) }.sortedBy { it.name.lowercase() }
    val looks = presets + yours
    val selectedId = profile?.let(context::sceneId)
    val on = profile?.let(context::isOn) == true
    val selected = looks.firstOrNull { it.id == selectedId } ?: scenes.firstOrNull { it.id == selectedId }
    val action = profile?.let(context::action)
    val byId = scenes.associateBy { it.id }
    val intro = action?.enterSceneId?.let(byId::get)
    val outro = action?.exitSceneId?.let(byId::get)
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    var slot by rememberSaveable { mutableStateOf(SequenceSlot.LOOP) }
    var livePhase by remember { mutableStateOf<Presenter.Phase?>(null) }

    // Intros and outros are short one-time looks: success, alerts, connect/disconnect and the
    // user's own looks.
    val oneShotCategories = setOf(
        SceneCategory.SUCCESS, SceneCategory.FAILURE, SceneCategory.CONNECTED, SceneCategory.DISCONNECTED, SceneCategory.ALERT, context.category,
    )
    val stagePresets = scenes.filter { BuiltInPresets.isBuiltIn(it.id) && it.category in oneShotCategories }
        .sortedWith(compareBy({ it.category != context.category }, { order.indexOf(it.id) }))

    fun save(f: (dev.glypher.core.model.Profile) -> dev.glypher.core.model.Profile) { profile?.let { active.save(f(it)) } }
    fun pick(id: String?) = when (slot) {
        SequenceSlot.LOOP -> id?.let { sceneId -> save { context.choose(it, sceneId) } }
        SequenceSlot.INTRO -> save { p -> context.updateAction(p) { it.copy(enterSceneId = id) } }
        SequenceSlot.OUTRO -> save { p -> context.updateAction(p) { it.copy(exitSceneId = id) } }
    }
    val slotSelected = when (slot) {
        SequenceSlot.LOOP -> selectedId
        SequenceSlot.INTRO -> action?.enterSceneId
        SequenceSlot.OUTRO -> action?.exitSceneId
    }

    Page(title = context.title, onBack = nav::back) {
        item(key = "toggle") {
            Group(listOf { shape: Shape ->
                ToggleRow(shape, context.title, context.blurb, on, enabled = profile != null) { v ->
                    profile?.let { active.save(context.setOn(it, v)) }
                }
            })
        }
        item(key = "preview") {
            Column(Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    if (on && context.hasSequence && action != null) {
                        SequencePreview(
                            intro, selected, outro.takeIf { context.canHaveOutro }, action.transition.takeIf { it != Transition.AUTO } ?: settings.transition,
                            settings.transitionMs.toLong(), t, ctx, 200.dp,
                        ) { livePhase = it }
                    } else {
                        ScenePreview(if (on) selected else null, t, ctx, 200.dp)
                    }
                }
                Text(
                    if (on) selected?.description ?: "" else "Off. Turn it on to pick a look",
                    style = MaterialTheme.typography.bodyLarge,
                    color = GlypherColors.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp, vertical = 16.dp),
                )
            }
        }
        if (context.hasSequence && on) {
            item(key = "sequence") {
                SectionHeader("Sequence")
                SequenceStrip(intro, selected, outro, context.canHaveOutro, slot, livePhase, t, ctx) { slot = it }
                Text(
                    when (slot) {
                        SequenceSlot.INTRO -> "Plays once when ${context.title.lowercase()} starts, then the loop takes over."
                        SequenceSlot.LOOP -> "Shows for as long as the moment lasts."
                        SequenceSlot.OUTRO -> "Plays once when it ends. Skipped if something more important comes in."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlypherColors.Muted,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
            item(key = "transition") {
                SectionHeader("Arrives with")
                TransitionPicker(
                    selected = action?.transition ?: Transition.AUTO,
                    t = t, ctx = ctx, durationMs = settings.transitionMs.toLong(),
                    includeDefault = true, defaultKind = settings.transition,
                ) { kind -> save { p -> context.updateAction(p) { it.copy(transition = kind) } } }
            }
        }
        if (slot != SequenceSlot.LOOP && context.hasSequence) {
            item(key = "stage-looks") {
                SectionHeader(if (slot == SequenceSlot.INTRO) "Intro" else "Outro")
                Group(listOf { shape: Shape -> RadioRow(shape, "None", "Go straight ${if (slot == SequenceSlot.INTRO) "to the loop" else "to what's next"}", slotSelected == null, leading = { ScenePreview(null, t, ctx, 72.dp) }) { pick(null) } })
                Spacer(Modifier.padding(top = 10.dp))
                LookGroup(stagePresets + yours, true, slotSelected, t, ctx) { pick(it) }
            }
        } else {
            item(key = "looks") {
                SectionHeader("Presets")
                LookGroup(presets, on, selectedId, t, ctx) { id -> profile?.let { active.save(context.choose(it, id)) } }
            }
        }
        item(key = "yours") {
            SectionHeader("Your looks")
            if (yours.isNotEmpty() && slot == SequenceSlot.LOOP) {
                LookGroup(yours, on, selectedId, t, ctx) { id -> profile?.let { active.save(context.choose(it, id)) } }
                Spacer(Modifier.padding(top = 10.dp))
            }
            Group(
                listOfNotNull(
                    { shape: Shape ->
                        NavRow(shape, "Make a new look", "Opens Studio, ready for ${context.title.lowercase()}") {
                            nav.go(Routes.studioNew(if (slot == SequenceSlot.LOOP) context.category else SceneCategory.SUCCESS))
                        }
                    },
                    selected?.takeIf { slot == SequenceSlot.LOOP }?.let { sel ->
                        { shape: Shape ->
                            NavRow(
                                shape,
                                if (BuiltInPresets.isBuiltIn(sel.id)) "Remix “${sel.name}”" else "Edit “${sel.name}”",
                                if (BuiltInPresets.isBuiltIn(sel.id)) "Opens a copy in Studio" else "Opens it in Studio",
                            ) { nav.go(Routes.studioEdit(sel.id)) }
                        }
                    },
                ),
            )
        }
    }
}

@Composable
private fun LookGroup(
    looks: List<dev.glypher.core.model.Scene>, on: Boolean, selectedId: String?, t: Long,
    ctx: dev.glypher.core.render.RenderContext, onPick: (String) -> Unit,
) {
    Group(
        looks.map { scene ->
            { shape: Shape ->
                RadioRow(
                    shape,
                    title = scene.name,
                    subtitle = scene.description.ifBlank { if (BuiltInPresets.isBuiltIn(scene.id)) null else "Made in Studio" },
                    selected = on && scene.id == selectedId,
                    leading = { ScenePreview(scene, t, ctx, 72.dp) },
                ) { onPick(scene.id) }
            }
        },
    )
}
