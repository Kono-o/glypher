package dev.glypher.engine

import android.content.Context
import android.os.SystemClock
import dev.glypher.data.GlypherDatabase
import dev.glypher.data.LibraryRepository
import dev.glypher.data.SettingsRepository
import dev.glypher.engine.context.BatterySource
import dev.glypher.engine.context.CallSource
import dev.glypher.engine.context.CameraSource
import dev.glypher.engine.context.ContextSource
import dev.glypher.engine.context.DeviceStateSource
import dev.glypher.engine.context.ScreenAndTimeSource
import dev.glypher.glyph.MatrixDriver
import dev.glypher.glyph.MatrixDrivers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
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

    /** Real driver on a Phone (4a) Pro, preview driver elsewhere. */
    val driver: MatrixDriver = MatrixDrivers.create(appContext)

    val director = Director(
        scope = scope,
        dispatcher = engineDispatcher,
        hub = hub,
        driver = driver,
        settings = settings.settings,
        profiles = library.profiles,
        scenes = library.scenes,
        monotonicClock = SystemClock::elapsedRealtime,
        wallClock = System::currentTimeMillis,
    )

    val sources: List<ContextSource> = listOf(
        BatterySource(),
        ScreenAndTimeSource(),
        CameraSource(),
        CallSource(),
        DeviceStateSource(),
    )

    private var sourcesStarted = false

    init {
        scope.launch { library.seedBuiltIns() }
    }

    /** Called by the engine service. Idempotent. */
    fun startEngine() {
        if (!sourcesStarted) {
            sources.forEach { safely("start ${it.name}") { it.start(appContext, hub) } }
            sourcesStarted = true
        }
        director.start()
    }

    fun stopEngine() {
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
