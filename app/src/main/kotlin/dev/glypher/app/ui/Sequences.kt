package dev.glypher.app.ui
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.offset

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.LayerEffect
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.app.ui.studio.CommitSlider
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Effects
import kotlin.math.roundToInt
import dev.glypher.core.render.HandoverClock
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.RenderContext
import dev.glypher.core.render.SceneTiming
import dev.glypher.core.render.Transitions

// ---------------------------------------------------------------------------------------------
// Transitions
// ---------------------------------------------------------------------------------------------

private const val HOLD_MS = 900L

/** How long a look stays alone: one-offs until just before their end, the rest a moment. */
private fun holdOf(scene: Scene, d: Long): Long =
    previewCycle(scene)?.let { (it - d / 3 - d / 2).coerceIn(HOLD_MS / 3, 3 * HOLD_MS) } ?: HOLD_MS

/** Two pictures handing over to each other forever with [kind]: clock → charging → clock … */
@Composable
fun TransitionPreview(kind: Transition, t: Long, ctx: RenderContext, durationMs: Long, size: Dp = 64.dp, from: Scene? = null, to: Scene? = null) {
    val compositor = LocalCompositor.current
    val a = from ?: BuiltInPresets.clock
    val b = to ?: BuiltInPresets.charging
    val d = durationMs.coerceAtLeast(1)
    // Each look plays from its start as it arrives and hands over near its end, as on the phone.
    val holdA = holdOf(a, d)
    val holdB = holdOf(b, d)
    val lt = t % (holdA + holdB + 2 * d)
    val frame = remember(kind, a, b, d, lt / 33, ctx.wallClockMs / 1000) {
        fun alone(s: Scene, at: Long) = compositor.render(s, HandoverClock.arriving(at, d), ctx)
        fun mixed(old: Scene, hold: Long, new: Scene, at: Long): Frame {
            val from = HandoverClock.arriving(d + hold, d)
            val end = previewCycle(old)?.let { (from / it + 1) * it - 1 }
            return Transitions.mix(kind, compositor.render(old, HandoverClock.leaving(from, end, at, d), ctx), alone(new, at), at.toFloat() / d)
        }
        when {
            lt < holdA -> alone(a, d + lt)
            lt < holdA + d -> mixed(a, holdA, b, lt - holdA)
            lt < holdA + d + holdB -> alone(b, lt - holdA)
            else -> mixed(b, holdB, a, lt - holdA - d - holdB)
        }
    }
    MatrixView(frame, Modifier.size(size), Transitions.label(kind))
}

/**
 * A row of live transition tiles. [includeDefault] adds "Default" (= the app-wide setting, shown
 * with [defaultKind]'s animation) for per-event choices.
 */
@Composable
fun TransitionPicker(
    selected: Transition,
    t: Long,
    ctx: RenderContext,
    durationMs: Long,
    includeDefault: Boolean,
    defaultKind: Transition,
    from: Scene? = null,
    to: Scene? = null,
    autoLabel: String = "Default",
    onPick: (Transition) -> Unit,
) {
    val options = (if (includeDefault) listOf(Transition.AUTO) else emptyList()) + Transitions.CHOICES
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        state = rememberLazyListState(options.indexOf(selected).coerceAtLeast(0)),
    ) {
        items(options, key = { it.name }) { kind ->
            val isSel = kind == selected
            val border by animateColorAsState(if (isSel) GlypherColors.White else GlypherColors.Card, label = "border")
            Column(
                Modifier
                    .width(104.dp)
                    .press(RoundedCornerShape(24.dp), GlypherColors.Card) { onPick(kind) }
                    .border(1.5.dp, border, RoundedCornerShape(24.dp))
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TransitionPreview(if (kind == Transition.AUTO) defaultKind else kind, t, ctx, durationMs, 68.dp, from, to)
                Text(
                    if (kind == Transition.AUTO) autoLabel else Transitions.label(kind),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSel) GlypherColors.White else GlypherColors.Muted,
                    modifier = Modifier.padding(top = 10.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Finishing effects
// ---------------------------------------------------------------------------------------------

/** A picture with [effect] laid over it the way the engine does it. */
@Composable
private fun EffectPreview(effect: LayerEffect?, scene: Scene, t: Long, ctx: RenderContext, size: Dp) {
    val compositor = LocalCompositor.current
    val frame = remember(effect, scene, t) {
        val plain = compositor.render(scene, previewCycle(scene)?.let { t % (it + 700) } ?: t, ctx)
        if (effect == null) plain else Effects.finish(plain, listOf(effect), t)
    }
    MatrixView(frame, Modifier.size(size), effect?.let { Effects.label(it.kind) } ?: "No effect")
}

/**
 * Finishing effects, each playing on [on], with sliders for the chosen one. With [includeDefault]
 * the first tile is the app-wide effect [default], reported through [onDefault].
 */
@Composable
fun EffectPicker(
    selected: LayerEffect?, t: Long, ctx: RenderContext, on: Scene = BuiltInPresets.clock,
    includeDefault: Boolean = false, isDefault: Boolean = false, default: LayerEffect? = null, onDefault: () -> Unit = {},
    onPick: (LayerEffect?) -> Unit,
) {
    val lead = if (includeDefault) 2 else 1
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        state = rememberLazyListState(if (isDefault || selected == null) 0 else Effects.FINISHES.indexOf(selected.kind) + lead),
    ) {
        if (includeDefault) item("default") { PickTile("Default", isDefault, onDefault) { EffectPreview(default, on, t, ctx, 68.dp) } }
        item("none") { PickTile("None", !isDefault && selected == null, { onPick(null) }) { EffectPreview(null, on, t, ctx, 68.dp) } }
        items(Effects.FINISHES, key = { it.name }) { kind ->
            val chosen = !isDefault && selected?.kind == kind
            PickTile(Effects.label(kind), chosen, { onPick(Effects.starter(kind)) }) { EffectPreview(if (chosen) selected else Effects.starter(kind), on, t, ctx, 68.dp) }
        }
    }
    if (!isDefault && selected != null) Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) { Card { EffectControls(selected, onPick) } }
}

/** Sliders for whatever this effect listens to. */
@Composable
internal fun EffectControls(e: LayerEffect, onChange: (LayerEffect) -> Unit) {
    val gives = e.kind in EffectKind.SPARKS..EffectKind.DUST && e.kind != EffectKind.CRUMBLE
    CommitSlider("Strength", e.amount, 0f..1f, { "${(it * 100).roundToInt()}%" }) { onChange(e.copy(amount = it)) }
    if (Effects.moves(e.kind)) CommitSlider("One round", e.periodMs.toFloat(), 100f..8_000f, { "%.1f s".format(it / 1000) }) { onChange(e.copy(periodMs = it.roundToInt())) }
    if (gives || e.kind in listOf(EffectKind.SHIMMER, EffectKind.SHOCKWAVE, EffectKind.RAIN_LIT, EffectKind.STROKE)) {
        CommitSlider(if (gives) "How many" else "Width", e.size, 0f..1f, { "${(it * 100).roundToInt()}%" }) { onChange(e.copy(size = it)) }
    }
    if (gives || e.kind == EffectKind.SHIMMER) CommitSlider("Direction", e.angle.toFloat(), 0f..360f, { "${it.roundToInt()}°" }) { onChange(e.copy(angle = it.roundToInt())) }
    if (Effects.moves(e.kind)) CommitSlider("Starts at", e.phase, 0f..1f, { "${(it * 100).roundToInt()}%" }) { onChange(e.copy(phase = it)) }
}

@Composable
private fun PickTile(label: String, chosen: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val border by animateColorAsState(if (chosen) GlypherColors.White else GlypherColors.Card, label = "border")
    Column(
        Modifier.width(104.dp).press(RoundedCornerShape(24.dp), GlypherColors.Card, onClick = onClick).border(1.5.dp, border, RoundedCornerShape(24.dp)).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        picture()
        Text(label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium, color = if (chosen) GlypherColors.White else GlypherColors.Muted, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Sequences: intro → loop → outro
// ---------------------------------------------------------------------------------------------

enum class SequenceSlot(val label: String) { INTRO("Intro"), LOOP("Loop"), OUTRO("Outro") }

/**
 * Plays an event exactly as the phone will: the real [Presenter] runs intro → loop → outro →
 * dark, then starts again. Runs on its own simulated clock so each pass starts cleanly.
 */
@Composable
fun SequencePreview(
    intro: Scene?,
    loop: Scene?,
    outro: Scene?,
    transition: Transition,
    durationMs: Long,
    t: Long,
    ctx: RenderContext,
    size: Dp,
    leave: Transition = Transition.AUTO,
    introHandover: Transition = Transition.AUTO,
    outroHandover: Transition = Transition.AUTO,
    onPhase: ((Presenter.Phase?) -> Unit)? = null,
) {
    val presenter = remember(intro?.id, loop?.id, outro?.id, transition, leave, durationMs, introHandover, outroHandover) { Presenter(LocalCompositorHolder.compositor) }
    val introLen = intro?.let { SceneTiming.onceLength(it) } ?: 0
    val outroLen = outro?.let { SceneTiming.onceLength(it) } ?: 0
    val loopLen = (loop?.let { SceneTiming.cycleOf(it) } ?: 2_500L).coerceIn(2_000L, 4_000L)
    val period = durationMs + introLen + loopLen + outroLen + durationMs + 300
    val lt = t % period
    val scenes = remember(intro, loop, outro) { listOfNotNull(intro, loop, outro).associateBy { it.id } }
    val lastLt = remember(presenter) { LongArray(1) }
    val (frame, phase) = remember(presenter, t) {
        if (loop == null) return@remember Frame.BLANK to null
        // Each pass starts from dark with a fresh state machine.
        if (lt < lastLt[0]) presenter.reset()
        lastLt[0] = lt
        val active = lt < durationMs + introLen + loopLen
        val target = if (active) {
            Presenter.Target("event", loop.id, 0, intro?.id, outro?.id, transition, priority = 1, leave = leave, introHandover = introHandover, outroHandover = outroHandover)
        } else null
        val out = presenter.step(target, emptyList(), if (active) setOf("event") else emptySet(), scenes::get, lt, ctx, transition.takeIf { it != Transition.AUTO } ?: Transition.FADE, durationMs)
        out.frame to out.status.phase
    }
    if (onPhase != null) SideEffect { onPhase(phase) }
    MatrixView(frame, Modifier.size(size), "Sequence preview")
}

/** Holder so non-composable code above can reuse one compositor per process. */
internal object LocalCompositorHolder {
    val compositor = dev.glypher.core.render.Compositor()
}

/** Three stages as round tiles joined by lines: the one being edited is outlined, the live one dotted red. */
@Composable
fun SequenceStrip(
    intro: Scene?,
    loop: Scene?,
    outro: Scene?,
    showOutro: Boolean,
    editing: SequenceSlot,
    playing: Presenter.Phase?,
    t: Long,
    ctx: RenderContext,
    /** The hand-overs between neighbouring stages: intro → main, main → outro. */
    links: List<Transition> = emptyList(),
    onLink: ((Int) -> Unit)? = null,
    /** How it arrives from whatever was showing, and how it leaves; tap to change (2 = in, 3 = out). */
    arrive: Transition? = null,
    leave: Transition? = null,
    fallback: Transition = Transition.FADE,
    transitionMs: Long = 400,
    /** The big preview, between the way in and the way out so the three share one band of height. */
    preview: @Composable () -> Unit,
    onSlot: (SequenceSlot) -> Unit,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        if (arrive != null || leave != null) Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            // Same weights as the stages below, so each arrow sits right over its stage.
            EdgeArrow(arrive, fallback, down = true, intro ?: loop, t, ctx, transitionMs, Modifier.weight(1f)) { onLink?.invoke(2) }
            Spacer(Modifier.weight(if (showOutro) 1.9f else 0.45f))
            EdgeArrow(leave, fallback, down = false, if (showOutro) outro ?: loop else loop, t, ctx, transitionMs, Modifier.weight(1f)) { onLink?.invoke(3) }
        }
        preview()
    }
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val slots = if (showOutro) SequenceSlot.entries else SequenceSlot.entries - SequenceSlot.OUTRO
        slots.forEachIndexed { i, slot ->
            if (i > 0) {
                // The line between two stages: tap it to choose how one hands over to the next.
                val kind = links.getOrNull(i - 1) ?: Transition.AUTO
                val link = onLink?.takeIf { (i == 1 && intro != null) || (i == 2 && outro != null) }
                Column(
                    Modifier.weight(0.45f).padding(bottom = 30.dp).then(if (link != null) Modifier.press(RoundedCornerShape(12.dp), GlypherColors.Black) { link(i - 1) } else Modifier)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FlowArrow(if (kind == Transition.AUTO) GlypherColors.Faint else GlypherColors.White, Modifier.padding(horizontal = 8.dp).fillMaxWidth().height(10.dp))
                    if (link != null) Text(
                        if (kind == Transition.AUTO) "+" else dev.glypher.core.render.Transitions.label(kind).uppercase(),
                        Modifier.padding(top = 4.dp), style = DotStyle.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                        color = if (kind == Transition.AUTO) GlypherColors.Faint else GlypherColors.White, maxLines = 1,
                    )
                }
            }
            val scene = when (slot) {
                SequenceSlot.INTRO -> intro
                SequenceSlot.LOOP -> loop
                SequenceSlot.OUTRO -> outro
            }
            val live = when (slot) {
                SequenceSlot.INTRO -> playing == Presenter.Phase.ENTER
                SequenceSlot.LOOP -> playing == Presenter.Phase.MAIN
                SequenceSlot.OUTRO -> playing == Presenter.Phase.EXIT
            }
            Column(
                Modifier.weight(1f).press(RoundedCornerShape(24.dp), GlypherColors.Black) { onSlot(slot) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(56.dp).clip(CircleShape)
                        .border(if (slot == editing) 2.dp else 1.dp, if (slot == editing) GlypherColors.White else GlypherColors.Outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (scene != null) ScenePreview(scene, t, ctx, 48.dp)
                    else Text("+", style = MaterialTheme.typography.headlineSmall, color = GlypherColors.Faint)
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (live) GlypherColors.Red else GlypherColors.Black))
                    Spacer(Modifier.width(6.dp))
                    Text(if (slot == SequenceSlot.LOOP && !showOutro) "MAIN" else slot.label.uppercase(), style = DotStyle.copy(fontSize = 13.sp, letterSpacing = 0.sp), color = if (slot == editing) GlypherColors.White else GlypherColors.Muted)
                    Spacer(Modifier.width(12.dp)) // balances the dot, so the label stays centred
                }
                Text(
                    scene?.name ?: "None",
                    style = MaterialTheme.typography.bodySmall,
                    color = GlypherColors.Muted,
                    maxLines = 1,
                )
            }
        }
    }
}


/** A line with a chevron that drifts along it, slowly, in the direction things flow. */
@Composable
fun FlowArrow(color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, vertical: Boolean = false, up: Boolean = false) {
    val drift by androidx.compose.animation.core.rememberInfiniteTransition(label = "flow").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.LinearEasing)), label = "drift",
    )
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val s = 4.dp.toPx()
        val stroke = 1.2.dp.toPx()
        if (!vertical) {
            drawLine(color.copy(alpha = color.alpha * 0.6f), androidx.compose.ui.geometry.Offset(0f, h / 2), androidx.compose.ui.geometry.Offset(w, h / 2), stroke)
            val x = s + (w - 2 * s) * drift
            val a = (if (drift < 0.15f) drift / 0.15f else if (drift > 0.85f) (1 - drift) / 0.15f else 1f)
            drawLine(color.copy(alpha = a), androidx.compose.ui.geometry.Offset(x - s, h / 2 - s), androidx.compose.ui.geometry.Offset(x, h / 2), stroke * 1.4f)
            drawLine(color.copy(alpha = a), androidx.compose.ui.geometry.Offset(x - s, h / 2 + s), androidx.compose.ui.geometry.Offset(x, h / 2), stroke * 1.4f)
        } else {
            drawLine(color.copy(alpha = color.alpha * 0.6f), androidx.compose.ui.geometry.Offset(w / 2, 0f), androidx.compose.ui.geometry.Offset(w / 2, h), stroke)
            val p = if (up) 1 - drift else drift
            val y = s + (h - 2 * s) * p
            val d = if (up) -s else s
            val a = (if (drift < 0.15f) drift / 0.15f else if (drift > 0.85f) (1 - drift) / 0.15f else 1f)
            drawLine(color.copy(alpha = a), androidx.compose.ui.geometry.Offset(w / 2 - s, y - d), androidx.compose.ui.geometry.Offset(w / 2, y), stroke * 1.4f)
            drawLine(color.copy(alpha = a), androidx.compose.ui.geometry.Offset(w / 2 + s, y - d), androidx.compose.ui.geometry.Offset(w / 2, y), stroke * 1.4f)
        }
    }
}

/** Above a stage: the transition's name, a circle playing it (from what was showing, or out to what comes next), and an arrow. */
@Composable
private fun EdgeArrow(kind: Transition?, fallback: Transition, down: Boolean, stage: Scene?, t: Long, ctx: RenderContext, ms: Long, modifier: Modifier, onClick: () -> Unit) {
    val k = kind ?: Transition.AUTO
    val shown = if (k == Transition.AUTO) fallback else k
    val bright = if (k == Transition.AUTO) GlypherColors.Muted else GlypherColors.White
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            (if (down) "IN · " else "OUT · ") + Transitions.label(shown).uppercase(),
            Modifier.padding(bottom = 6.dp), style = DotStyle.copy(fontSize = 11.sp, letterSpacing = 0.sp), color = bright, maxLines = 1,
        )
        Box(
            Modifier.size(56.dp).press(CircleShape, GlypherColors.Black, onClick = onClick).border(1.dp, if (k == Transition.AUTO) GlypherColors.Outline else GlypherColors.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Coming in: the clock handing over to the first stage. Going out: the last stage handing back.
            val idle = BuiltInPresets.clock
            TransitionPreview(shown, t, ctx, ms, 48.dp, if (down) idle else stage, if (down) stage else idle)
        }
        // The same gap above and below as the side arrows leave beside the stages.
        FlowArrow(bright, Modifier.padding(vertical = 8.dp).width(16.dp).height(30.dp), vertical = true, up = !down)
    }
}
