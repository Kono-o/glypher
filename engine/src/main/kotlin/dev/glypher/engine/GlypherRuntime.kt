package dev.glypher.engine

import android.content.Context
import android.os.SystemClock
import dev.glypher.data.GlyphVault
import dev.glypher.data.GlypherDatabase
import dev.glypher.data.LibraryRepository
import dev.glypher.data.PackRepository
import dev.glypher.engine.connect.AppLink
import dev.glypher.data.SettingsRepository
import dev.glypher.engine.context.AudioAndModesSource
import dev.glypher.engine.context.BatterySource
import dev.glypher.engine.context.VolumeSource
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
    val packs = PackRepository(java.io.File(appContext.filesDir, "packs"))
    val icons = AppIcons(appContext, scope)
    val library = LibraryRepository(database, packs, icons.scenes)
    val settings = SettingsRepository(appContext)
    val hub = ContextHub(SystemClock::elapsedRealtime)

    private val _toyBound = MutableStateFlow(false)

    /** Real driver on a Phone (4a) Pro, preview driver elsewhere. */
    val driver: MatrixDriver = MatrixDrivers.create(appContext)

    /** Apps that plug into Glypher, and projects made here. */
    val apps: AppLink = AppLink(appContext, scope, packs, library, settings, hub)

    /** Copies of what the user made, in a folder of theirs. */
    internal val contactNames by lazy { ContactNames(appContext, scope, library) }
    /** Call after contacts permission is granted, so renames start being followed. */
    fun followContacts() = contactNames.start()
    val vault = GlyphVault(appContext, scope, library, packs, { apps.import(it) }, { apps.forget(it) })

    /** Battery temperature, network speed and the like, read only when asked for. */
    val liveValues = LiveValues(appContext)

    @Volatile private var brightness = 0.8f

    /** Toys, games and tools. They run while open in the app, whichever AOD toy is selected. */
    val toys: ToyHost = ToyHost(
        appContext, scope, Dispatchers.Default, driver, { brightness * director.ambient },
        onFinished = { toy, score -> scope.launch { settings.recordScore(toy.id, score, toy.lowerIsBetter) } },
        onReleased = { director.reassert() },
    )

    private val ambientLight by lazy { AmbientLight(appContext) { director.ambient = it } }
    /** Room light as 0..1 while auto dimming is on, for the brightness control to show. */
    val ambient get() = ambientLight.level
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
        VolumeSource(),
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
     * readable setting for the selected AOD toy, so being bound is the only evidence we get. Also true
     * for the short while after an update in which [ToyStandIn] fills in for the system.
     */
    val toyBound: StateFlow<Boolean> = _toyBound.asStateFlow()

    private val standIn = ToyStandIn(appContext, scope) { endStandIn() }

    // The system only binds the toy while the always-on display is up, so "not bound" usually just means
    // the screen is on. Glypher counts as picked from its last bind until the screen goes off and the
    // system doesn't bind it within a few seconds (another toy was picked), or the AOD toy is switched off.
    private val toyPrefs = appContext.getSharedPreferences("toy", android.content.Context.MODE_PRIVATE)
    private val _toySetUp = MutableStateFlow(dev.glypher.glyph.ToySelection.isGlypher(appContext) ?: (toyPrefs.getBoolean("selected", standIn.everBound) && aodToyOn()))
    private fun aodToyOn() = runCatching { android.provider.Settings.System.getInt(appContext.contentResolver, "toy_aod_switch", 1) == 1 }.getOrDefault(true)
    private fun setPicked(on: Boolean) { toyPrefs.edit().putBoolean("selected", on).apply(); _toySetUp.value = on && aodToyOn() }
    /** Look again, e.g. when the app comes back to the front after the user visited the Glyph app. */
    fun recheckToy() {
        // The system's toy list says it outright; without it, go by the last bind.
        _toySetUp.value = dev.glypher.glyph.ToySelection.isGlypher(appContext) ?: ((toyPrefs.getBoolean("selected", false) || _toyBound.value) && aodToyOn())
    }
    /** Glypher has been picked as the Glyph Toy (it has been bound at least once), even if not bound this moment. */
    val toySetUp: StateFlow<Boolean> = _toySetUp.asStateFlow()

    /** The system bound the toy, or let go of it. */
    @Synchronized
    internal fun setToyBound(bound: Boolean) {
        standIn.remember(bound)
        _toyBound.value = bound
        if (bound) setPicked(true)
        if (bound) hold(TOY)
        // Only after the toy holds the engine, so it doesn't stop in between.
        if (standIn.active) { standIn.end(); release(STAND_IN) }
        if (!bound) release(TOY)
    }

    /** After an update: go on drawing if Glypher was the toy, instead of leaving the last picture frozen. */
    @Synchronized
    internal fun resumeAfterUpdate() {
        if (_toyBound.value || !standIn.wasBound) return
        android.util.Log.i("Glypher", "Updated while the toy was on; drawing until the system binds it again")
        standIn.begin()
        _toyBound.value = true
        hold(STAND_IN)
    }

    @Synchronized
    private fun endStandIn() {
        if (!standIn.active) return
        standIn.end()
        _toyBound.value = false
        release(STAND_IN)
    }

    init {
        dev.glypher.glyph.ToySelection.watch(appContext) { recheckToy() }
        androidx.core.content.ContextCompat.registerReceiver(appContext, object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) {
                if (dev.glypher.glyph.ToySelection.isGlypher(appContext) != null) return
                scope.launch { kotlinx.coroutines.delay(6_000); if (!_toyBound.value && toyPrefs.getBoolean("selected", false)) setPicked(false) }
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch { settings.settings.collect { brightness = it.brightness; toys.haptics = it.toyHaptics; ambientLight.enabled = it.autoDim } }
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
            safely("look for apps") { apps.scan() }
            icons.start()
            vault.start()
            contactNames.start()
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
        private const val TOY = "toy"
        private const val STAND_IN = "toy after update"
        @Volatile private var instance: GlypherRuntime? = null

        fun get(context: Context): GlypherRuntime =
            instance ?: synchronized(this) { instance ?: GlypherRuntime(context).also { instance = it } }
    }
}
