package dev.glypher.engine

import android.content.Context
import android.os.SystemClock
import dev.glypher.data.GlypherDatabase
import dev.glypher.data.LibraryRepository
import dev.glypher.data.SettingsRepository
import dev.glypher.engine.context.AudioAndModesSource
import dev.glypher.engine.context.BatterySource
import dev.glypher.engine.context.BluetoothSource
import dev.glypher.engine.context.WifiSource
import dev.glypher.engine.context.CallSource
import dev.glypher.engine.context.CameraSource
import dev.glypher.engine.context.ContextSource
import dev.glypher.engine.context.DeviceStateSource
import dev.glypher.engine.context.GallerySource
import dev.glypher.engine.context.MotionSource
import dev.glypher.engine.context.SystemModesSource
import dev.glypher.engine.context.ScreenAndTimeSource
import dev.glypher.engine.context.needsMotion
import dev.glypher.glyph.MatrixDriver
import dev.glypher.glyph.MatrixDrivers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers

/**
 * Process-wide object graph (manual DI). Glypher runs in one process and its system-bound
 * services (engine FGS, AOD toy, notification listener) must share exactly one driver, one hub and
 * one director, so a small explicit container is simpler than a DI framework.
 */
class GlypherRuntime private constructor(context: Context) {
    val appContext: Context = context.applicationContext

    @OptIn(ExperimentalCoroutinesApi::class)
    private val engineDispatcher = Dispatchers.Default.limitedParallelism(1)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: GlypherDatabase = GlypherDatabase.create(appContext)
    val library = LibraryRepository(database)
    val settings = SettingsRepository(appContext)
    val hub = ContextHub(SystemClock::elapsedRealtime)

    private val _toyBound = MutableStateFlow(false)

    /** Real driver on a Phone (4a) Pro, preview driver elsewhere. */
    val driver: MatrixDriver = MatrixDrivers.create(appContext)

    /** Battery temperature, network speed and the like, read only when asked for. */
    val liveValues = LiveValues(appContext)

    @Volatile private var brightness = 0.8f

    /** Toys, games and tools. They run while open in the app, whichever AOD toy is selected. */
    val toys: ToyHost = ToyHost(
        appContext, scope, Dispatchers.Default, driver, { brightness },
        onFinished = { toy, score -> scope.launch { settings.recordScore(toy.id, score, toy.lowerIsBetter) } },
        onReleased = { director.reassert() },
    )

    val director: Director = Director(
        scope = scope,
        dispatcher = engineDispatcher,
        hub = hub,
        driver = driver,
        settings = settings.settings,
        profiles = library.profiles,
        scenes = library.scenes,
        toyActive = _toyBound,
        toyOpen = toys.playing,
        lookup = liveValues,
        monotonicClock = SystemClock::elapsedRealtime,
        wallClock = System::currentTimeMillis,
        systemHour24 = { android.text.format.DateFormat.is24HourFormat(appContext) },
        loadTurns = settings::lookTurns,
        saveTurns = settings::setLookTurns,
    )

    private val motion = MotionSource()

    val sources: List<ContextSource> = listOf(
        BatterySource(),
        ScreenAndTimeSource(),
        CameraSource(),
        CallSource(),
        DeviceStateSource(),
        BluetoothSource(),
        WifiSource(),
        AudioAndModesSource(),
        SystemModesSource(),
        GallerySource(),
        motion,
    )

    private var sourcesStarted = false
    private val holders = HashSet<String>()

    /**
     * True while the system has Glypher's Always-on Glyph Toy bound. Nothing OS exposes no API or
     * readable setting for the selected AOD toy, so being bound is the only evidence we get.
     */
    val toyBound: StateFlow<Boolean> = _toyBound.asStateFlow()

    internal fun setToyBound(bound: Boolean) {
        _toyBound.value = bound
    }

    init {
        scope.launch { settings.settings.collect { brightness = it.brightness; toys.haptics = it.toyHaptics } }
        scope.launch { settings.settings.map { it.mediaApps }.distinctUntilChanged().collect { hub.mediaChoices = it } }
        // The motion sensor is only listened to while a rule that is switched on needs it.
        scope.launch {
            combine(library.profiles, settings.settings) { profiles, s -> (profiles.firstOrNull { it.id == s.activeProfileId } ?: profiles.firstOrNull())?.rules.orEmpty() }
                .map { rules -> rules.any { it.enabled && it.needsMotion() } }
                .distinctUntilChanged()
                .collect(motion::setNeeded)
        }
        // Message text is only looked at while some rule wants to find words in it.
        scope.launch {
            library.profiles.collect { list ->
                val names = list.flatMap { p -> p.who.flatMap { it.names } }
                hub.chosenNames = names.map(Faces::key).toSet()
                safely("tidy faces") { Faces.keepOnly(appContext, names) }
            }
        }
        // A rule can start a game: opened when the rule takes over, put away when it's over.
        scope.launch {
            val game = dev.glypher.core.rules.RuleGame()
            val rules = combine(library.profiles, settings.settings) { profiles, s -> (profiles.firstOrNull { it.id == s.activeProfileId } ?: profiles.firstOrNull())?.rules.orEmpty() to s.enabled }
            combine(director.state, toys.state, rules, _toyBound) { d, t, r, bound -> Triple(d.decision?.base?.ruleId, t, r.first to (r.second && bound)) }.collect { (base, toy, rb) ->
                val (r, allowed) = rb
                when (val step = game.step(r, base, toy?.info?.id, toy?.finished != null, allowed, SystemClock.elapsedRealtime())) {
                    is dev.glypher.core.rules.RuleGame.Step.Open -> safely("start a rule's game") { toys.open(step.toyId, settings.toys.first()[step.toyId]?.options.orEmpty()) }
                    dev.glypher.core.rules.RuleGame.Step.Close -> toys.close()
                    dev.glypher.core.rules.RuleGame.Step.Stay -> Unit
                }
            }
        }
        scope.launch { library.profiles.collect { list -> hub.wantsText = list.any { p -> p.who.any { it.enabled && it.isReady && it.words.isNotEmpty() } } } }
        scope.launch {
            safely("seed built-ins") {
                settings.setSeededBuiltInRules(library.seedBuiltIns(settings.seededBuiltInRules()))
            }
        }
    }

    /**
     * Keeps the engine running while at least one holder wants it. There are two holders: the AOD
     * toy service while the system has it bound, and the app UI while it is on screen (for the
     * live preview). Glypher has no foreground service, so nothing else keeps it alive.
     * Only the toy holder lets frames reach the hardware (see [toyBound]).
     */
    @Synchronized
    fun hold(holder: String) {
        if (holders.add(holder) && holders.size == 1) startEngine()
    }

    @Synchronized
    fun release(holder: String) {
        if (holders.remove(holder) && holders.isEmpty()) stopEngine()
    }

    /** Re-registers context sources, e.g. after a permission grant lets CallSource listen. */
    @Synchronized
    fun restartSources() {
        if (!sourcesStarted) return
        sources.forEach { safely("stop ${it.name}") { it.stop(appContext) } }
        sources.forEach { safely("start ${it.name}") { it.start(appContext, hub) } }
    }

    private fun startEngine() {
        if (!sourcesStarted) {
            sources.forEach { safely("start ${it.name}") { it.start(appContext, hub) } }
            sourcesStarted = true
        }
        director.start()
    }

    private fun stopEngine() {
        director.stop()
        if (sourcesStarted) {
            sources.forEach { safely("stop ${it.name}") { it.stop(appContext) } }
            sourcesStarted = false
        }
    }

    suspend fun isEnabled(): Boolean = settings.settings.first().enabled

    companion object {
        @Volatile private var instance: GlypherRuntime? = null

        fun get(context: Context): GlypherRuntime =
            instance ?: synchronized(this) { instance ?: GlypherRuntime(context).also { instance = it } }
    }
}
