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
 * hand-over starts mid-transition, the half-mixed picture becomes the starting point so nothing
 * jumps.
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
        /** When the rule started (engine clock); the main look's animation time counts from here. */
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
        val transition: Transition,
        val leave: Transition,
        val introHandover: Transition,
        val outroHandover: Transition,
        var phase: Phase,
        var phaseStart: Long,
        var mainStart: Long,
    ) {
        fun sceneId(): String? = when (phase) {
            Phase.ENTER -> enterSceneId
            Phase.MAIN -> mainSceneId
            Phase.EXIT -> exitSceneId
        }

        fun time(now: Long) = (now - if (phase == Phase.MAIN) mainStart else phaseStart).coerceAtLeast(0)
    }

    private sealed interface From {
        data class Live(val stage: Stage) : From
        data class Still(val frame: Frame) : From
    }

    private class Handover(val from: From, val kind: Transition, val start: Long, val duration: Long)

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
            cur == null -> if (desired != null) begin(desired, now, scenes, defaultTransition, transitionMs, from = From.Still(Frame.BLANK))
            desired == null -> when {
                cur.key == OFF -> Unit
                cur.phase == Phase.EXIT -> pending = null
                canExit(cur, stillActive, Int.MAX_VALUE, scenes) -> startExit(cur, null, now, transitionMs)
                else -> goOff(now, defaultTransition, transitionMs)
            }
            cur.key == desired.key && cur.mainSceneId == desired.sceneId -> {
                if (cur.phase == Phase.EXIT) {
                    // The context came back during the outro: return to the loop.
                    cur.phase = Phase.MAIN
                    pending = null
                }
            }
            cur.key == desired.key -> {
                // Same rule, a different look was picked: hand over without replaying the intro.
                begin(desired.copy(enterSceneId = null), now, scenes, defaultTransition, transitionMs)
            }
            cur.phase == Phase.EXIT -> {
                if (desired.priority < cur.priority) begin(desired, now, scenes, defaultTransition, transitionMs) else pending = desired
            }
            canExit(cur, stillActive, desired.priority, scenes) -> startExit(cur, desired, now, transitionMs)
            else -> begin(desired, now, scenes, defaultTransition, transitionMs)
        }

        // ---- 2. Advance timed phases --------------------------------------------------------
        current?.let { st ->
            if (st.phase == Phase.ENTER) {
                val len = st.enterSceneId?.let(scenes)?.let { SceneTiming.onceLength(it) } ?: 0
                if (now - st.phaseStart >= len) {
                    st.phase = Phase.MAIN
                    st.mainStart = now
                    val kind = st.introHandover
                    if (kind != Transition.AUTO && kind != Transition.CUT && transitionMs > 0) {
                        handover = Handover(From.Still(lastFrame), kind, now, transitionMs.coerceIn(MIN_MS, MAX_MS))
                    }
                }
            }
            if (st.phase == Phase.EXIT) {
                val len = st.exitSceneId?.let(scenes)?.let { SceneTiming.onceLength(it) } ?: 0
                if (now - st.phaseStart >= len) {
                    val next = pending
                    pending = null
                    if (next != null && scenes(next.sceneId) != null) begin(next, now, scenes, defaultTransition, transitionMs)
                    else goOff(now, defaultTransition, transitionMs)
                }
            }
        }
        handover?.let { if (now - it.start >= it.duration) { handover = null; cameFrom = null } }

        // ---- 3. Render -----------------------------------------------------------------------
        val stage = current
        val base = render(stage, scenes, now, ctx)
        val h = handover
        val progress = h?.let { ((now - it.start).toFloat() / it.duration).coerceIn(0f, 1f) } ?: 1f
        val mixed = if (h == null) base else {
            val from = when (val f = h.from) {
                is From.Still -> f.frame
                is From.Live -> render(f.stage, scenes, now, ctx)
            }
            Transitions.mix(h.kind, from, base, progress)
        }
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
            stageWake(stage, scenes, now, ctx)?.let { wakes += it }
            when (stage.phase) {
                Phase.ENTER -> stage.enterSceneId?.let(scenes)?.let { wakes += stage.phaseStart + SceneTiming.onceLength(it) }
                Phase.EXIT -> stage.exitSceneId?.let(scenes)?.let { wakes += stage.phaseStart + SceneTiming.onceLength(it) }
                Phase.MAIN -> Unit
            }
        }
        (h?.from as? From.Live)?.let { stageWake(it.stage, scenes, now, ctx)?.let(wakes::add) }
        for (o in overlays) {
            safely(o.scene.id) { compositor.nextChangeAt(o.scene, o.time, ctx) }?.let { wakes += now + (it - o.time) }
            val ms = overlayMs(o, transitionMs)
            if (o.enter.moves() && o.time < ms) wakes += now + FRAME_MS
            if (o.leave.moves() && o.endsIn != null) wakes += now + (o.endsIn - ms).coerceAtLeast(FRAME_MS)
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
        val ms = overlayMs(o, transitionMs)
        return when {
            o.enter.moves() && o.time < ms -> Transitions.mix(o.enter, Frame.BLANK, frame, o.time.toFloat() / ms, glow = false)
            o.leave.moves() && o.endsIn != null && o.endsIn < ms -> Transitions.mix(o.leave, frame, Frame.BLANK, 1 - o.endsIn.coerceAtLeast(0).toFloat() / ms, glow = false)
            else -> frame
        }
    }

    // ---- internals ------------------------------------------------------------------------------

    private fun canExit(cur: Stage, stillActive: Set<String>, nextPriority: Int, scenes: (String) -> Scene?): Boolean =
        cur.key != OFF && cur.exitSceneId != null && scenes(cur.exitSceneId) != null &&
            cur.key !in stillActive && nextPriority > cur.priority

    private fun startExit(cur: Stage, next: Target?, now: Long, transitionMs: Long) {
        // The outro takes over from the loop with a quick cross-fade, unless the event says otherwise.
        handover = when (val kind = cur.outroHandover) {
            Transition.AUTO -> Handover(From.Still(lastFrame), Transition.FADE, now, OUTRO_FADE_MS)
            Transition.CUT -> null
            else -> Handover(From.Still(lastFrame), kind, now, transitionMs.coerceIn(MIN_MS, MAX_MS))
        }
        cur.phase = Phase.EXIT
        cur.phaseStart = now
        pending = next
    }

    private fun begin(
        target: Target,
        now: Long,
        scenes: (String) -> Scene?,
        defaultTransition: Transition,
        transitionMs: Long,
        from: From? = null,
    ) {
        val hasIntro = target.enterSceneId?.let(scenes) != null && target.key !in introduced
        if (hasIntro) introduced += target.key
        val next = Stage(
            key = target.key,
            mainSceneId = target.sceneId,
            enterSceneId = target.enterSceneId.takeIf { hasIntro },
            exitSceneId = target.exitSceneId,
            priority = target.priority,
            transition = target.transition,
            leave = target.leave,
            introHandover = target.introHandover,
            outroHandover = target.outroHandover,
            phase = if (hasIntro) Phase.ENTER else Phase.MAIN,
            phaseStart = now,
            // Keep the rule's own clock (one-shots are timed from it) unless an intro delays the loop.
            mainStart = if (hasIntro) now else minOf(target.since, now),
        )
        val kind = current?.let { target.arrivals[it.key] }?.takeUnless { it == Transition.AUTO }
            ?: current?.takeIf { it.key != target.key && it.key !in stillActive }?.leave?.takeUnless { it == Transition.AUTO }
            ?: target.transition.takeIf { it != Transition.AUTO } ?: defaultTransition
        val previous = current
        cameFrom = previous?.key
        val origin = from ?: when {
            handover != null -> From.Still(lastFrame)
            previous == null -> From.Still(Frame.BLANK)
            else -> From.Live(previous)
        }
        handover = if (kind == Transition.CUT || kind == Transition.AUTO || transitionMs <= 0) null
        else Handover(origin, kind, now, transitionMs.coerceIn(MIN_MS, MAX_MS))
        current = next
        pending = null
    }

    private fun goOff(now: Long, defaultTransition: Transition, transitionMs: Long) {
        // An "off" stage renders dark; scenes never contain the id [OFF].
        begin(Target(OFF, OFF, now, transition = defaultTransition), now, { null }, defaultTransition, transitionMs)
    }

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
    }
}
