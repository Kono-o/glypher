package dev.glypher.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import dev.glypher.app.ui.GlypherShell
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.connect.AppScreen
import dev.glypher.app.ui.connect.AskSheet
import dev.glypher.app.ui.context.ContextScreen
import dev.glypher.app.ui.studio.StudioScreen
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.theme.GlypherTheme
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.SceneCategory
import dev.glypher.engine.GlypherRuntime

/** A page of Glypher opened from another app. Finishing returns to that app. */
class ConnectActivity : ComponentActivity() {
    private val runtime by lazy { GlypherRuntime.get(this) }
    private val holder = "page@${System.identityHashCode(this)}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.BLACK), SystemBarStyle.dark(Color.BLACK))
        val what = intent.data?.authority
        val owner = intent.data?.pathSegments?.getOrNull(0)
        val event = intent.data?.pathSegments?.getOrNull(1)
        if (owner == null || runtime.packs[owner] == null) return finish()
        setContent {
            GlypherTheme {
                GlypherShell(runtime) {
                    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { mutableStateListOf(*it.toTypedArray()) })) {
                        mutableStateListOf(if (what == "open") Routes.app(owner) else "page")
                    }
                    val nav = Navigator(stack, onLeave = ::finish)
                    BackHandler { nav.back() }
                    Box(Modifier.fillMaxSize().background(GlypherColors.Black).systemBarsPadding().imePadding()) {
                        val route = nav.current
                        when {
                            route.startsWith("context/") -> ContextScreen(runtime, route.removePrefix("context/"), nav)
                            route.startsWith("connect/") -> AppScreen(runtime, route.removePrefix("connect/"), nav)
                            route.startsWith("studio/edit/") -> StudioScreen(runtime, nav, openSceneId = route.removePrefix("studio/edit/"))
                            route.startsWith("studio/new/") -> StudioScreen(runtime, nav, newCategory = SceneCategory.valueOf(route.removePrefix("studio/new/")))
                            what == "create" -> StudioScreen(runtime, nav, newCategory = SceneCategory.GENERAL, forEvent = event, forApp = owner)
                            what == "edit" && event != null -> StudioScreen(runtime, nav, openSceneId = rememberSaveable { "event:${AppIds.rule(owner, event)}" }, forEvent = event, forApp = owner)
                            else -> androidx.compose.runtime.LaunchedEffect(Unit) { finish() }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() { super.onStart(); runtime.hold(holder) }
    override fun onStop() { runtime.release(holder); super.onStop() }
}

/** The question whether an app may use the matrix, as a sheet over that app. */
class AskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        val runtime = GlypherRuntime.get(this)
        val owner = intent.data?.pathSegments?.firstOrNull()
        if (owner == null || runtime.packs[owner] == null) return finish()
        setContent {
            GlypherTheme {
                GlypherShell(runtime) { AskSheet(runtime, owner) { allowed -> setResult(if (allowed == true) RESULT_OK else RESULT_CANCELED); finish() } }
            }
        }
    }
}
