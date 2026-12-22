package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition

/** How long one play-through of a scene lasts, or null for endless live content. */
object SceneTiming {
    fun cycleOf(scene: Scene): Long? = scene.cycleMs?.takeIf { it > 0 } ?: scene.layers.mapNotNull { layer ->
        (layer.source as? FramesSource)?.frames?.sumOf { it.durationMs.coerceAtLeast(1).toLong() }
    }.maxOrNull()

    /** Length of a one-time play: the timeline, or the ONCE drawings, or [fallback]. */
    fun onceLength(scene: Scene, fallback: Long = 1_500L): Long = scene.cycleMs?.takeIf { it > 0 } ?: scene.layers.mapNotNull { layer ->
        (layer.source as? FramesSource)?.takeIf { it.loop == LoopMode.ONCE }?.frames?.sumOf { it.durationMs.coerceAtLeast(1).toLong() }
    }.maxOrNull() ?: cycleOf(scene) ?: fallback
}

/**
 * The presentation state machine that sits between the rule engine and the matrix.
 *
 * The rule engine decides *what* should show; the presenter decides *how it gets there*:
 *
 * ```
 *            takes over                  intro done
 *   (off) ───────────────▶ ENTER ───────────────────▶ MAIN ◀──┐ context back
 *     ▲                     │ (no intro: straight to MAIN)    │
 *     │                     ▼                                  │
 *     └──── transition ◀── EXIT ◀──── rule ended, outro set ───┘
 * ```
 *
 * Every hand-over between two stages (a different rule, a different look for the same rule, the
 * end of an outro) runs a [Transition]. A rule's outro only plays when the rule itself ended and
 * what follows is less important; an incoming call never waits for the charging outro. If a new
 * hand-over starts mid-transition, the still-running mix becomes the starting point so nothing
 * jumps or freezes. During a hand-over both looks keep moving on a [HandoverClock]: the old one to
 * its end, the new one from its start.
 *
 * Pure and single-threaded: the engine calls [step] from its loop, previews call it from tests.
 */
class Presenter(
    private val compositor: Compositor = Compositor(),
    /** Told about scenes that throw while rendering; they render blank instead of crashing. */
    private val onRenderError: (sceneId: String, Throwable) -> Unit = { _, _ -> },
) {
    /** What should be on screen, as decided by the rules. */
    data class Target(
        /** Identity of the source: a rule id, or "idle". A different key means a different state. */
        val key: String,
        val sceneId: String,
        /** When the rule started (engine clock). The look itself always plays from its start as it arrives. */
        val since: Long,
        val enterSceneId: String? = null,
        val exitSceneId: String? = null,
        /** How this target arrives. AUTO = the default passed to [step]. */
        val transition: Transition = Transition.AUTO,
        /** Rule order, 0 = most important. Idle is [Int.MAX_VALUE]. */
        val priority: Int = Int.MAX_VALUE,
        /** Hand-overs chosen for one particular source: source key → transition. Beats [transition]. */
        val arrivals: Map<String, Transition> = emptyMap(),
        /** How this target leaves once its moment is over. AUTO = however the next one arrives. */
        val leave: Transition = Transition.AUTO,
        /** Intro → main look. AUTO = straight on. */
        val introHandover: Transition = Transition.AUTO,
        /** Main look → outro. AUTO = a quick fade. */
        val outroHandover: Transition = Transition.AUTO,
    )

    /** A scene on top of the base. [time] is its own clock; [endsIn] is known for timed ones. */
    data class Overlay(val scene: Scene, val time: Long, val endsIn: Long? = null, val enter: Transition = Transition.AUTO, val leave: Transition = Transition.AUTO)

    enum class Phase { ENTER, MAIN, EXIT }

    /** Public snapshot for the UI ("Charging · intro", "Dissolving to Clock"). */
    data class Status(
        val key: String?,
        val sceneId: String?,
        val phase: Phase?,
        val transition: Transition?,
        val transitionProgress: Float = 1f,
        /** What was showing before [key], while a hand-over is running. */
        val fromKey: String? = null,
    )

    data class Output(val frame: Frame, val nextWakeAt: Long?, val status: Status)

    private class Stage(
        val key: String,
        val mainSceneId: String?,
        val enterSceneId: String?,
        val exitSceneId: String?,
        val priority: Int,
        val leave: Transition,
        val introHandover: Transition,
        val outroHandover: Transition,
        var phase: Phase,
        var phaseStart: Long,
        /** Length of the hand-over this phase arrived with; its clock eases in over it. */
        var ease: Long = 0,
    ) {
        /** This phase's clock at the last picture shown. */
        var seen = 0L

        fun sceneId(): String? = when (phase) {
            Phase.ENTER -> enterSceneId
            Phase.MAIN -> mainSceneId
            Phase.EXIT -> exitSceneId
        }

        fun time(now: Long) = HandoverClock.arriving(now - phaseStart, ease)

        /** When this phase's clock reads [time] (exact once it has eased in; early otherwise). */
        fun whenAt(time: Long) = phaseStart + time + if (time >= ease / 3) HandoverClock.lag(ease) else 0

        fun enter(phase: Phase, now: Long, ease: Long) {
            this.phase = phase
            phaseStart = now
            this.ease = ease
            seen = 0
        }
    }

    private sealed interface From {
        data class Still(val frame: Frame) : From
        /** A look on its way out, playing on from [from] and no further than [end]. */
        class Leaving(val sceneId: String?, val from: Long, val end: Long?) : From
        /** A hand-over that was itself interrupted: it carries on underneath. */
        class Mixed(val handover: Handover, val top: Leaving) : From
    }

    private class Handover(val from: From, val kind: Transition, val start: Long, val duration: Long) {
        val depth: Int = if (from is From.Mixed) from.handover.depth + 1 else 1
        fun progress(now: Long) = ((now - start).toFloat() / duration).coerceIn(0f, 1f)
    }

    private var current: Stage? = null
    private var pending: Target? = null
    private var handover: Handover? = null
    private var lastFrame: Frame = Frame.BLANK
    /**
     * Rules whose intro already played during their current activation. Getting the screen back
     * after an interruption (a call while charging) resumes the loop without replaying the intro.
     */
    private val introduced = HashSet<String>()
    private var cameFrom: String? = null
    private var stillActive: Set<String> = emptySet()

    /** Forget everything (master switch off, profile change): the next target appears from dark. */
    fun reset() {
        current = null
        pending = null
        handover = null
        lastFrame = Frame.BLANK
        introduced.clear()
    }

    /**
     * Advance to [now] and render.
     *
     * @param target what the rules want as the base picture, or null for dark.
     * @param overlays scenes drawn on top (with their own animation time), unaffected by hand-overs.
     * @param stillActive keys whose rule is still active (shown or hidden); used to tell "ended" from "interrupted".
     */
    fun step(
        target: Target?,
        overlays: List<Overlay>,
        stillActive: Set<String>,
        scenes: (String) -> Scene?,
        now: Long,
        ctx: RenderContext,
        defaultTransition: Transition,
        transitionMs: Long,
    ): Output {
        val desired = target?.takeIf { scenes(it.sceneId) != null }
        val cur = current
        introduced.retainAll(stillActive)
        this.stillActive = stillActive

        // ---- 1. React to what the rules want ------------------------------------------------
        when {
            cur == null -> if (desired != null) begin(desired, now, scenes, ctx, defaultTransition, transitionMs, from = From.Still(Frame.BLANK))
            desired == null -> when {
                cur.key == OFF -> Unit
                cur.phase == Phase.EXIT -> pending = null
                canExit(cur, stillActive, Int.MAX_VALUE, scenes) -> startExit(cur, null, now, scenes, ctx, transitionMs)
                else -> goOff(now, scenes, ctx, defaultTransition, transitionMs)
            }
            cur.key == desired.key && cur.mainSceneId == desired.sceneId -> {
                if (cur.phase == Phase.EXIT) {
                    // The context came back during the outro: return to the loop.
                    handover = Handover(leaving(cur, scenes, now, ctx), Transition.FADE, now, OUTRO_FADE_MS)
                    cur.enter(Phase.MAIN, now, OUTRO_FADE_MS)
                    pending = null
                }
            }
            cur.key == desired.key -> {
                // Same rule, a different look was picked: hand over without replaying the intro.
                begin(desired.copy(enterSceneId = null), now, scenes, ctx, defaultTransition, transitionMs)
            }
            cur.phase == Phase.EXIT -> {
                if (desired.priority < cur.priority) begin(desired, now, scenes, ctx, defaultTransition, transitionMs) else pending = desired
            }
            // A cut means now: no waiting for the old look's outro (the volume level, for one).
            desired.transition == Transition.CUT -> begin(desired, now, scenes, ctx, defaultTransition, transitionMs)
            canExit(cur, stillActive, desired.priority, scenes) -> startExit(cur, desired, now, scenes, ctx, transitionMs)
            else -> begin(desired, now, scenes, ctx, defaultTransition, transitionMs)
        }

        // ---- 2. Advance timed phases --------------------------------------------------------
        current?.let { st ->
            if (st.phase == Phase.ENTER) {
                val len = onceLength(st.enterSceneId, scenes)
                // Unless told otherwise, the intro fades into the main glyph.
                val kind = st.introHandover.takeIf { it != Transition.AUTO } ?: Transition.FADE
                val ms = handoverMs(kind, transitionMs)
                if (st.time(now) >= len - lead(len, ms)) {
                    handover = if (ms > 0) Handover(leaving(st, scenes, now, ctx), kind, now, ms) else handover
                    st.enter(Phase.MAIN, now, ms)
                }
            }
            if (st.phase == Phase.EXIT) {
                if (st.time(now) >= exitAt(st, scenes, defaultTransition, transitionMs)) {
                    val next = pending
                    pending = null
                    if (next != null && scenes(next.sceneId) != null) begin(next, now, scenes, ctx, defaultTransition, transitionMs)
                    else goOff(now, scenes, ctx, defaultTransition, transitionMs)
                }
            }
        }
        handover?.let { if (now - it.start >= it.duration) { handover = null; cameFrom = null } }

        // ---- 3. Render -----------------------------------------------------------------------
        val stage = current
        val base = render(stage, scenes, now, ctx)
        val h = handover
        val progress = h?.progress(now) ?: 1f
        stage?.let { it.seen = it.time(now) }
        val mixed = if (h == null) base else Transitions.mix(h.kind, origin(h, scenes, now, ctx), base, progress)
        val frame = if (overlays.isEmpty()) mixed else {
            val px = mixed.toIntArray()
            overlays.forEach { o ->
                val top = overlay(o, ctx, transitionMs)
                for (i in px.indices) px[i] = maxOf(px[i], top[i])
            }
            Frame.of(px)
        }
        lastFrame = mixed

        // ---- 4. When must we come back? -----------------------------------------------------
        val wakes = ArrayList<Long>()
        if (h != null) wakes += now + FRAME_MS
        if (stage != null) {
            if (h == null) stageWake(stage, scenes, now, ctx)?.let { wakes += it }
            when (stage.phase) {
                Phase.ENTER -> onceLength(stage.enterSceneId, scenes).let { len -> wakes += stage.whenAt(len - lead(len, handoverMs(stage.introHandover, transitionMs))) }
                Phase.EXIT -> wakes += stage.whenAt(exitAt(stage, scenes, defaultTransition, transitionMs))
                Phase.MAIN -> Unit
            }
        }
        for (o in overlays) {
            safely(o.scene.id) { compositor.nextChangeAt(o.scene, o.time, ctx) }?.let { wakes += now + (it - o.time) }
            if (o.time < inMs(o, transitionMs)) wakes += now + FRAME_MS
            if (o.endsIn != null) wakes += now + (o.endsIn - outMs(o, transitionMs)).coerceAtLeast(FRAME_MS)
        }

        val status = Status(
            key = stage?.key?.takeIf { it != OFF },
            sceneId = stage?.sceneId(),
            phase = stage?.phase?.takeIf { stage.key != OFF },
            transition = h?.kind,
            transitionProgress = progress,
            fromKey = cameFrom?.takeIf { h != null && stage?.phase != Phase.EXIT && it != OFF && it != stage?.key },
        )
        return Output(frame, wakes.filter { it > now }.minOrNull() ?: wakes.minOrNull()?.let { now + 1 }, status)
    }

    private fun Transition.moves() = this != Transition.AUTO && this != Transition.CUT
    private fun overlayMs(o: Overlay, transitionMs: Long) = transitionMs.coerceIn(1, MAX_MS).let { ms -> o.endsIn?.let { minOf(ms, (o.time + it) / 2) } ?: ms }.coerceAtLeast(1)

    private fun overlay(o: Overlay, ctx: RenderContext, transitionMs: Long): Frame {
        val frame = safely(o.scene.id) { compositor.render(o.scene, o.time, ctx) } ?: return Frame.BLANK
        val inMs = inMs(o, transitionMs)
        val outMs = outMs(o, transitionMs)
        return when {
            o.time < inMs -> Transitions.mix(o.enter.soft(), Frame.BLANK, frame, o.time.toFloat() / inMs, glow = false)
            o.endsIn != null && o.endsIn < outMs -> Transitions.mix(o.leave.soft(), frame, Frame.BLANK, 1 - o.endsIn.coerceAtLeast(0).toFloat() / outMs, glow = false)
            else -> frame
        }
    }

    // Things played on top come and go with a quick, quiet fade unless told otherwise: popping in reads as a glitch.
    private fun Transition.soft() = if (this == Transition.AUTO) Transition.FADE else this
    private fun inMs(o: Overlay, transitionMs: Long) = if (o.enter == Transition.CUT) 0 else if (o.enter == Transition.AUTO) minOf(SOFT_IN_MS, overlayMs(o, transitionMs)) else overlayMs(o, transitionMs)
    private fun outMs(o: Overlay, transitionMs: Long) = if (o.leave == Transition.CUT) 0 else if (o.leave == Transition.AUTO) minOf(SOFT_OUT_MS, overlayMs(o, transitionMs)) else overlayMs(o, transitionMs)

    // ---- internals ------------------------------------------------------------------------------

    private fun canExit(cur: Stage, stillActive: Set<String>, nextPriority: Int, scenes: (String) -> Scene?): Boolean =
        cur.key != OFF && cur.exitSceneId != null && scenes(cur.exitSceneId) != null &&
            cur.key !in stillActive && nextPriority > cur.priority

    private fun onceLength(id: String?, scenes: (String) -> Scene?): Long = id?.let(scenes)?.let { SceneTiming.onceLength(it) } ?: 0

    /** Length of a hand-over with [kind]; 0 = an instant switch. */
    private fun handoverMs(kind: Transition, transitionMs: Long): Long = if (kind.moves() && transitionMs > 0) transitionMs.coerceIn(MIN_MS, MAX_MS) else 0

    /** Intros and outros start handing over a little before they end, so their last moves carry into it. */
    private fun lead(len: Long, handoverMs: Long): Long = minOf(handoverMs, len) / 2

    /** The point in an outro where the next look starts coming in. */
    private fun exitAt(st: Stage, scenes: (String) -> Scene?, defaultTransition: Transition, transitionMs: Long): Long {
        val next = pending?.takeIf { scenes(it.sceneId) != null } ?: offTarget(0, defaultTransition)
        val len = onceLength(st.exitSceneId, scenes)
        return len - lead(len, handoverMs(kindFor(next, defaultTransition), transitionMs))
    }

    /** What [st] looks like while it goes: the look itself, or the hand-over it was still in the middle of. */
    private fun leaving(st: Stage, scenes: (String) -> Scene?, now: Long, ctx: RenderContext): From {
        val id = st.sceneId()
        val scene = id?.let(scenes)
        val t = st.time(now)
        val (from, end) = when {
            scene == null -> t to null
            // Intros and outros play once by definition.
            st.phase != Phase.MAIN -> (SceneTiming.onceLength(scene) - 1).coerceAtLeast(0).let { minOf(t, it) to it }
            else -> safely(id) { HandoverClock.window(scene, t, st.seen) { compositor.render(scene, it, ctx) } } ?: (t to null)
        }
        val look = From.Leaving(id, from, end)
        val running = handover?.takeIf { now - it.start < it.duration } ?: return look
        return if (running.depth < MAX_DEPTH) From.Mixed(running, look) else From.Still(lastFrame)
    }

    /** The picture [h] starts from, as it looks at [now]. */
    private fun origin(h: Handover, scenes: (String) -> Scene?, now: Long, ctx: RenderContext): Frame {
        fun look(l: From.Leaving): Frame {
            val scene = l.sceneId?.let(scenes) ?: return Frame.BLANK
            return safely(l.sceneId) { compositor.render(scene, HandoverClock.leaving(l.from, l.end, now - h.start, h.duration), ctx) } ?: Frame.BLANK
        }
        return when (val f = h.from) {
            is From.Still -> f.frame
            is From.Leaving -> look(f)
            is From.Mixed -> f.handover.progress(now).let { p ->
                if (p >= 1f) look(f.top) else Transitions.mix(f.handover.kind, origin(f.handover, scenes, now, ctx), look(f.top), p)
            }
        }
    }

    private fun startExit(cur: Stage, next: Target?, now: Long, scenes: (String) -> Scene?, ctx: RenderContext, transitionMs: Long) {
        // The outro takes over from the loop with a quick cross-fade, unless the event says otherwise.
        val auto = cur.outroHandover == Transition.AUTO
        val ms = if (auto) OUTRO_FADE_MS else handoverMs(cur.outroHandover, transitionMs)
        handover = if (ms <= 0) null else Handover(leaving(cur, scenes, now, ctx), if (auto) Transition.FADE else cur.outroHandover, now, ms)
        cur.enter(Phase.EXIT, now, ms)
        pending = next
    }

    /** How [target] arrives: this pair's own choice, then how the old look leaves, then its own, then the default. */
    private fun kindFor(target: Target, defaultTransition: Transition): Transition =
        current?.let { target.arrivals[it.key] }?.takeUnless { it == Transition.AUTO }
            ?: current?.takeIf { it.key != target.key && it.key !in stillActive }?.leave?.takeUnless { it == Transition.AUTO }
            ?: target.transition.takeIf { it != Transition.AUTO } ?: defaultTransition

    private fun begin(
        target: Target,
        now: Long,
        scenes: (String) -> Scene?,
        ctx: RenderContext,
        defaultTransition: Transition,
        transitionMs: Long,
        from: From? = null,
    ) {
        val hasIntro = target.enterSceneId?.let(scenes) != null && target.key !in introduced
        if (hasIntro) introduced += target.key
        val kind = kindFor(target, defaultTransition)
        val ms = handoverMs(kind, transitionMs)
        val next = Stage(
            key = target.key,
            mainSceneId = target.sceneId,
            enterSceneId = target.enterSceneId.takeIf { hasIntro },
            exitSceneId = target.exitSceneId,
            priority = target.priority,
            leave = target.leave,
            introHandover = target.introHandover,
            outroHandover = target.outroHandover,
            phase = if (hasIntro) Phase.ENTER else Phase.MAIN,
            // Always from its first picture, also when it gets the screen back half way through.
            phaseStart = now,
            ease = ms,
        )
        val previous = current
        cameFrom = previous?.key
        handover = if (ms <= 0) null
        else Handover(from ?: previous?.let { leaving(it, scenes, now, ctx) } ?: From.Still(Frame.BLANK), kind, now, ms)
        current = next
        pending = null
    }

    /** An "off" stage renders dark; scenes never contain the id [OFF]. */
    private fun offTarget(now: Long, defaultTransition: Transition) = Target(OFF, OFF, now, transition = defaultTransition)

    private fun goOff(now: Long, scenes: (String) -> Scene?, ctx: RenderContext, defaultTransition: Transition, transitionMs: Long) =
        begin(offTarget(now, defaultTransition), now, scenes, ctx, defaultTransition, transitionMs)

    private fun render(stage: Stage?, scenes: (String) -> Scene?, now: Long, ctx: RenderContext): Frame {
        val id = stage?.sceneId() ?: return Frame.BLANK
        val scene = scenes(id) ?: return Frame.BLANK
        return safely(id) { compositor.render(scene, stage.time(now), ctx) } ?: Frame.BLANK
    }

    private fun stageWake(stage: Stage, scenes: (String) -> Scene?, now: Long, ctx: RenderContext): Long? {
        val id = stage.sceneId() ?: return null
        val scene = scenes(id) ?: return null
        val t = stage.time(now)
        return safely(id) { compositor.nextChangeAt(scene, t, ctx) }?.let { now + (it - t) }
    }

    private inline fun <T> safely(sceneId: String, block: () -> T): T? = try {
        block()
    } catch (e: Exception) {
        onRenderError(sceneId, e)
        null
    }

    companion object {
        const val OFF = "off"
        const val FRAME_MS = 33L
        const val OUTRO_FADE_MS = 180L
        const val MIN_MS = 80L
        const val MAX_MS = 3_000L
        const val SOFT_IN_MS = 140L
        const val SOFT_OUT_MS = 220L
        /** Interrupted hand-overs kept running underneath each other before settling for a still. */
        private const val MAX_DEPTH = 3
    }
}
