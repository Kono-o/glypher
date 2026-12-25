package dev.glypher.engine

import dev.glypher.core.model.ContextKey
import dev.glypher.core.rules.QuietHours
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.Effects
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.SceneTiming
import dev.glypher.core.render.RenderContext
import dev.glypher.core.rules.ContextEvent
import dev.glypher.core.rules.Decision
import dev.glypher.core.rules.EngineState
import dev.glypher.core.rules.LookPicker
import dev.glypher.core.rules.RuleEngine
import dev.glypher.core.rules.RuleStatus
import dev.glypher.core.rules.RuleTrace
import dev.glypher.data.ClockFormat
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
    /** Quiet hours are turning the matrix down or off. */
    val quiet: Boolean = false,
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
    /** True while a toy from the app is drawing on the matrix itself. */
    private val toyOpen: Flow<Boolean>,
    private val monotonicClock: () -> Long,
    private val wallClock: () -> Long,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val systemHour24: () -> Boolean = { true },
    /** Remembers whose turn it is for shuffled looks. */
    private val loadTurns: suspend () -> Map<String, Long> = { emptyMap() },
    private val saveTurns: suspend (Map<String, Long>) -> Unit = {},
    /** Values looked up only when a glyph on screen asks for them. */
    private val lookup: (String) -> String? = { null },
    private val compositor: Compositor = Compositor(),
) {
    private val _state = MutableStateFlow(DirectorState())
    val state: StateFlow<DirectorState> = _state.asStateFlow()

    private val poke = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null

    // Confined to [dispatcher].
    private var currentSettings = GlypherSettings()

    /** Room light, 0..1, from [AmbientLight] when auto dimming is on; 1 otherwise. */
    @Volatile var ambient = 1f
        set(v) { if (field != v) { field = v; reassert() } }
    private var profileList: List<Profile> = emptyList()
    private var sceneMap: Map<String, Scene> = emptyMap()
    private var engineState = EngineState()
    private val pendingEvents = ArrayList<ContextEvent>()
    private val pendingDismissals = HashSet<String>()
    private var lastSubmitAt = Long.MIN_VALUE / 2
    private var lastReassertAt = 0L
    private var showing = false
    private var toyBound = false
    /** 1, or how far quiet hours turn the matrix down right now. */
    private var quietFactor = 1f
    private var playing = false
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
            launch { toyOpen.collect { playing = it; if (it) showing = false else driver.invalidate(); poke() } }
            launch { hub.events.collect { pendingEvents += it; poke() } }
            launch { hub.dismissals.collect { pendingDismissals += it; poke() } }
            engineState = engineState.copy(starts = loadTurns() + engineState.starts)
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
            if (outputAllowed()) driver.submit(MatrixChannel.TOY, _state.value.frame, currentSettings.brightness * ambient * quietFactor)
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
        val profile = (profileList.firstOrNull { it.id == s.activeProfileId } ?: profileList.firstOrNull())?.expanded()
        if (!s.enabled || profile == null) {
            if (showing && !playing) { driver.clear(MatrixChannel.APP); showing = false }
            pendingEvents.clear(); pendingDismissals.clear()
            presenter.reset()
            _state.value = _state.value.copy(decision = null, trace = emptyList(), frame = Frame.BLANK, presentation = Presenter.Status(null, null, null, null))
            return null
        }

        val snapshot = hub.snapshot.value
        val wall = wallClock()
        val localMinute = (wall + zone().rules.getOffset(java.time.Instant.ofEpochMilli(wall)).totalSeconds * 1_000L).floorDiv(60_000L)
        val evaluation = ruleEngine.evaluate(profile, snapshot, pendingEvents.toList(), pendingDismissals.toSet(), engineState, now, localMinute)
        val everyTime = profile.rules.filter { it.action.shuffle?.everyMinutes == Shuffle.EVERY_TIME }.map { it.id } +
            listOfNotNull(Profile.IDLE_KEY.takeIf { profile.idleShuffle?.everyMinutes == Shuffle.EVERY_TIME })
        if (everyTime.any { evaluation.state.starts[it] != engineState.starts[it] }) {
            val turns = evaluation.state.starts.filterKeys { it in everyTime }
            scope.launch { safely("save look turns") { saveTurns(turns) } }
        }
        pendingEvents.clear()
        pendingDismissals.clear()
        engineState = evaluation.state
        val decision = evaluation.decision

        val ctx = RenderContext(values = snapshot.values, wallClockMs = wall, zone = zone(),
            hour24 = when (s.clockFormat) { ClockFormat.H12 -> false; ClockFormat.H24 -> true; ClockFormat.SYSTEM -> systemHour24() },
            lookup = lookup,
        )
        val ruleIndex = profile.rules.withIndex().associate { it.value.id to it.index }
        val target = decision.base?.let { d ->
            val action = d.ruleId?.let { id -> profile.rules.firstOrNull { it.id == id }?.action }
            fun pick(id: String) = IconIds.resolve(id, d.app) { it in sceneMap }
            Presenter.Target(
                key = d.ruleId ?: IDLE_KEY,
                arrivals = profile.routes[d.ruleId ?: IDLE_KEY].orEmpty(),
                sceneId = pick(d.sceneId),
                since = d.since,
                enterSceneId = action?.enterSceneId?.let(::pick),
                exitSceneId = action?.exitSceneId?.let(::pick),
                transition = action?.transition ?: Transition.AUTO,
                leave = action?.exitTransition ?: Transition.AUTO,
                introHandover = action?.introHandover ?: Transition.AUTO,
                outroHandover = action?.outroHandover ?: Transition.AUTO,
                priority = d.ruleId?.let { ruleIndex[it] } ?: Int.MAX_VALUE,
            )
        }
        val overlays = decision.overlays.mapNotNull { d ->
            val action = profile.rules.firstOrNull { it.id == d.ruleId }?.action
            val endsIn = engineState.activations[d.ruleId]?.expiresAt?.let { it - now }
            sceneMap[IconIds.resolve(d.sceneId, d.app) { it in sceneMap }]?.let {
                Presenter.Overlay(it, (now - d.since).coerceAtLeast(0), endsIn, action?.transition ?: Transition.AUTO, action?.exitTransition ?: Transition.AUTO)
            }
        }
        val stillActive = evaluation.trace
            .filter { it.status == RuleStatus.SHOWING || it.status == RuleStatus.ACTIVE_HIDDEN }
            .mapTo(HashSet()) { it.ruleId }
        val out = presenter.step(target, overlays, stillActive, sceneMap::get, now, ctx, s.transition, s.transitionMs.toLong())
        // The finishing effect: the event's own, or the one from Settings.
        val finishing = out.status.key?.let { key -> profile.rules.firstOrNull { it.id == key }?.action?.effects } ?: listOfNotNull(s.effect)
        val frame = Effects.finish(out.frame, finishing, now)
        val dark = out.status.key == null && overlays.isEmpty() && out.status.transition == null

        // The picture is always computed for the in-app mirror, but it only reaches the hardware
        // when Glypher owns the matrix. Otherwise the app channel would cover the user's chosen toy.
        val allowed = outputAllowed()
        val hours = QuietHours(s.quietFrom, s.quietTo).takeIf { s.quiet }
        val minuteOfDay = localMinute.mod(QuietHours.DAY.toLong()).toInt()
        val quiet = hours?.covers(minuteOfDay) == true
        // A call or an alarm is worth seeing even when the matrix is otherwise dark.
        val urgent = snapshot.isActive(ContextKey.CALL_RINGING) || snapshot.isActive(ContextKey.ALARM_RINGING)
        quietFactor = when {
            !quiet -> 1f
            urgent -> s.quietLevel.coerceAtLeast(URGENT_LEVEL)
            else -> s.quietLevel
        }
        if (dark || !allowed || quietFactor == 0f) {
            if (showing && !playing) driver.clear(MatrixChannel.APP)
            showing = false
        } else {
            val reassertDue = s.reassertMs > 0 && now - lastReassertAt >= s.reassertMs
            if (reassertDue) { driver.invalidate(); lastReassertAt = now }
            driver.submit(MatrixChannel.APP, frame, s.brightness * ambient * quietFactor)
            lastSubmitAt = now
            showing = true
        }
        _state.value = _state.value.copy(
            decision = decision, trace = evaluation.trace, frame = frame, outputAllowed = allowed, presentation = out.status, quiet = quiet,
        )

        // When must we wake next?
        val minFrameGap = 1000L / s.maxFps.coerceIn(1, 60)
        val finishWake = if (!dark && finishing.any { Effects.moves(it.kind) }) now + minFrameGap else null
        val renderWake = listOfNotNull(out.nextWakeAt, finishWake).minOrNull()?.coerceAtLeast(lastSubmitAt + minFrameGap)
        val expiryWake = engineState.activations.values.mapNotNull { it.expiresAt }.minOrNull()
        val holdWake = profile.rules.mapNotNull { r ->
            engineState.shownSince[r.id]?.plus(r.action.minDisplayMs)?.takeIf { it > now }
        }.minOrNull()
        val reassertWake = if (showing && s.reassertMs > 0) lastReassertAt + s.reassertMs else null
        // Looks that change by the hour or day: be awake when their turn is over.
        val turnWake = listOfNotNull(decision.base).plus(decision.overlays).mapNotNull { d ->
            val shuffle = if (d.ruleId == null) profile.idleShuffle else profile.rules.firstOrNull { it.id == d.ruleId }?.action?.shuffle
            shuffle?.everyMinutes?.takeIf { it > 0 }?.let { now + LookPicker.minutesLeft(localMinute, it) * 60_000 - wall.mod(60_000L) }
        }.minOrNull()
        val quietWake = hours?.minutesUntilChange(minuteOfDay)?.let { now + it * 60_000L - wall.mod(60_000L) }
        return listOfNotNull(renderWake, expiryWake, holdWake, reassertWake, turnWake, quietWake).minOrNull()
    }

    /** Frames reach the hardware only while Glypher is the active Always-on Glyph Toy. */
    private fun outputAllowed() = toyBound && !playing

    private companion object {
        const val ERROR_RETRY_MS = 5_000L
        const val URGENT_LEVEL = 0.25f
        const val IDLE_KEY = Profile.IDLE_KEY
    }
}
