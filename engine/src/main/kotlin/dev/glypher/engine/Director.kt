package dev.glypher.engine

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.SceneTiming
import dev.glypher.core.render.RenderContext
import dev.glypher.core.rules.ContextEvent
import dev.glypher.core.rules.Decision
import dev.glypher.core.rules.EngineState
import dev.glypher.core.rules.RuleEngine
import dev.glypher.core.rules.RuleStatus
import dev.glypher.core.rules.RuleTrace
import dev.glypher.data.GlypherSettings
import dev.glypher.glyph.MatrixChannel
import dev.glypher.glyph.MatrixDriver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/** What the director is doing, for the Home screen, the "Why?" panel and diagnostics. */
data class DirectorState(
    val running: Boolean = false,
    val decision: Decision? = null,
    val trace: List<RuleTrace> = emptyList(),
    val frame: Frame = Frame.BLANK,
    val nextWakeInMs: Long? = null,
    /** False when the picture is only mirrored in the app because another AOD toy owns the matrix. */
    val outputAllowed: Boolean = false,
    /** Which stage of the state machine is showing: intro, loop, outro, and any hand-over. */
    val presentation: Presenter.Status = Presenter.Status(null, null, null, null),
)

/**
 * The engine loop: context + rules -> decision -> composited frame -> driver.
 *
 * It sleeps until something changes (a context, an event, settings, the library) or until the
 * renderer says the picture will change ([Compositor.nextChangeAt]), capped by maxFps. Static
 * scenes therefore cost no CPU between context changes. All work runs on [dispatcher], which must
 * be single-threaded so state needs no locking.
 */
class Director(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val hub: ContextHub,
    private val driver: MatrixDriver,
    private val settings: Flow<GlypherSettings>,
    private val profiles: Flow<List<Profile>>,
    private val scenes: Flow<List<Scene>>,
    /** True while the system has Glypher's AOD toy bound, i.e. Glypher is the selected toy. */
    private val toyActive: Flow<Boolean>,
    private val monotonicClock: () -> Long,
    private val wallClock: () -> Long,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val compositor: Compositor = Compositor(),
) {
    private val _state = MutableStateFlow(DirectorState())
    val state: StateFlow<DirectorState> = _state.asStateFlow()

    private val poke = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null

    // Confined to [dispatcher].
    private var currentSettings = GlypherSettings()
    private var profileList: List<Profile> = emptyList()
    private var sceneMap: Map<String, Scene> = emptyMap()
    private var engineState = EngineState()
    private val pendingEvents = ArrayList<ContextEvent>()
    private val pendingDismissals = HashSet<String>()
    private var lastSubmitAt = Long.MIN_VALUE / 2
    private var lastReassertAt = 0L
    private var showing = false
    private var toyBound = false
    private val ruleEngine = RuleEngine(sceneCycleMs = { id -> sceneMap[id]?.let(SceneTiming::onceLength) })
    /** Scenes that threw while rendering, with when we last logged it (to avoid log spam). */
    private val brokenScenes = HashMap<String, Long>()
    private val presenter = Presenter(compositor) { id, e ->
        val now = monotonicClock()
        if ((brokenScenes[id] ?: Long.MIN_VALUE / 2) + 60_000 < now) {
            brokenScenes[id] = now
            android.util.Log.e("Glypher", "Scene $id failed to render; showing it blank", e)
        }
    }

    fun start() {
        if (job != null) return
        driver.acquire()
        job = scope.launch(dispatcher) {
            launch { settings.collect { currentSettings = it; poke() } }
            launch { profiles.collect { profileList = it; poke() } }
            launch { scenes.collect { list -> sceneMap = list.associateBy { it.id }; poke() } }
            launch { hub.snapshot.collect { poke() } }
            launch { toyActive.collect { toyBound = it; poke() } }
            launch { hub.events.collect { pendingEvents += it; poke() } }
            launch { hub.dismissals.collect { pendingDismissals += it; poke() } }
            _state.value = _state.value.copy(running = true)
            loop()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        driver.clear(MatrixChannel.APP)
        driver.release()
        showing = false
        _state.value = DirectorState(running = false)
    }

    /** Wake the loop now (e.g. after the AOD toy tick or a screen-on event). */
    fun poke() {
        poke.trySend(Unit)
    }

    /** Re-send the current frame even if unchanged (after firmware lights may have covered it). */
    fun reassert() {
        driver.invalidate()
        poke()
    }

    /** Called by the AOD toy on each EVENT_AOD: mirror the current picture on the toy channel. */
    fun pushToToy() {
        scope.launch(dispatcher) {
            if (outputAllowed()) driver.submit(MatrixChannel.TOY, _state.value.frame, currentSettings.brightness)
        }
    }

    private suspend fun loop() {
        while (currentCoroutineContext().isActive) {
            val now = monotonicClock()
            // A failing scene must never take the engine (and the app) down: log, show nothing, retry later.
            val nextWake = try {
                tick(now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Glypher", "Engine tick failed", e)
                now + ERROR_RETRY_MS
            }
            val wait = nextWake?.let { (it - monotonicClock()).coerceAtLeast(1) }
            _state.value = _state.value.copy(nextWakeInMs = wait)
            if (wait == null) poke.receive() else withTimeoutOrNull(wait) { poke.receive() }
        }
    }

    /** One evaluation + render. Returns the monotonic time of the next needed wake-up, or null. */
    private fun tick(now: Long): Long? {
        val s = currentSettings
        val profile = profileList.firstOrNull { it.id == s.activeProfileId } ?: profileList.firstOrNull()
        if (!s.enabled || profile == null) {
            if (showing) { driver.clear(MatrixChannel.APP); showing = false }
            pendingEvents.clear(); pendingDismissals.clear()
            presenter.reset()
            _state.value = _state.value.copy(decision = null, trace = emptyList(), frame = Frame.BLANK, presentation = Presenter.Status(null, null, null, null))
            return null
        }

        val snapshot = hub.snapshot.value
        val evaluation = ruleEngine.evaluate(profile, snapshot, pendingEvents.toList(), pendingDismissals.toSet(), engineState, now)
        pendingEvents.clear()
        pendingDismissals.clear()
        engineState = evaluation.state
        val decision = evaluation.decision

        val ctx = RenderContext(values = snapshot.values, wallClockMs = wallClock(), zone = zone())
        val ruleIndex = profile.rules.withIndex().associate { it.value.id to it.index }
        val target = decision.base?.let { d ->
            val action = d.ruleId?.let { id -> profile.rules.firstOrNull { it.id == id }?.action }
            Presenter.Target(
                key = d.ruleId ?: IDLE_KEY,
                sceneId = d.sceneId,
                since = d.since,
                enterSceneId = action?.enterSceneId,
                exitSceneId = action?.exitSceneId,
                transition = action?.transition ?: Transition.AUTO,
                priority = d.ruleId?.let { ruleIndex[it] } ?: Int.MAX_VALUE,
            )
        }
        val overlays = decision.overlays.mapNotNull { d -> sceneMap[d.sceneId]?.let { it to (now - d.since).coerceAtLeast(0) } }
        val stillActive = evaluation.trace
            .filter { it.status == RuleStatus.SHOWING || it.status == RuleStatus.ACTIVE_HIDDEN }
            .mapTo(HashSet()) { it.ruleId }
        val out = presenter.step(target, overlays, stillActive, sceneMap::get, now, ctx, s.transition, s.transitionMs.toLong())
        val frame = out.frame
        val dark = out.status.key == null && overlays.isEmpty() && out.status.transition == null

        // The picture is always computed for the in-app mirror, but it only reaches the hardware
        // when Glypher owns the matrix. Otherwise the app channel would cover the user's chosen toy.
        val allowed = outputAllowed()
        if (dark || !allowed) {
            if (showing) { driver.clear(MatrixChannel.APP); showing = false }
        } else {
            val reassertDue = s.reassertMs > 0 && now - lastReassertAt >= s.reassertMs
            if (reassertDue) { driver.invalidate(); lastReassertAt = now }
            driver.submit(MatrixChannel.APP, frame, s.brightness)
            lastSubmitAt = now
            showing = true
        }
        _state.value = _state.value.copy(
            decision = decision, trace = evaluation.trace, frame = frame, outputAllowed = allowed, presentation = out.status,
        )

        // When must we wake next?
        val minFrameGap = 1000L / s.maxFps.coerceIn(1, 60)
        val renderWake = out.nextWakeAt?.coerceAtLeast(lastSubmitAt + minFrameGap)
        val expiryWake = engineState.activations.values.mapNotNull { it.expiresAt }.minOrNull()
        val holdWake = profile.rules.mapNotNull { r ->
            engineState.shownSince[r.id]?.plus(r.action.minDisplayMs)?.takeIf { it > now }
        }.minOrNull()
        val reassertWake = if (showing && s.reassertMs > 0) lastReassertAt + s.reassertMs else null
        return listOfNotNull(renderWake, expiryWake, holdWake, reassertWake).minOrNull()
    }

    /** Frames reach the hardware only while Glypher is the active Always-on Glyph Toy. */
    private fun outputAllowed() = toyBound

    private companion object {
        const val ERROR_RETRY_MS = 5_000L
        const val IDLE_KEY = "idle"
    }
}
