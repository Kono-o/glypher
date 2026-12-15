package dev.glypher.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import dev.glypher.app.ui.context.ContextScreen
import dev.glypher.app.ui.home.HomeScreen
import dev.glypher.app.ui.rules.RulesScreen
import dev.glypher.app.ui.settings.SettingsScreen
import dev.glypher.app.ui.simulator.SimulatorScreen
import dev.glypher.app.ui.studio.StudioScreen
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime

/** Screens are plain route strings so the back stack survives rotation. */
object Routes {
    const val HOME = "home"
    const val STUDIO = "studio"
    const val SIMULATOR = "simulator"
    const val PRIORITY = "priority"
    const val SETTINGS = "settings"
    fun context(c: GlyphContext) = "context/${c.name}"
    fun studioNew(category: dev.glypher.core.model.SceneCategory) = "studio/new/${category.name}"
    fun studioEdit(sceneId: String) = "studio/edit/$sceneId"
}

class Navigator(private val stack: MutableList<String>) {
    val current: String get() = stack.last()
    val depth: Int get() = stack.size
    fun go(route: String) { stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun GlypherRoot(runtime: GlypherRuntime) {
    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { mutableStateListOf(*it.toTypedArray()) })) {
        mutableStateListOf(Routes.HOME)
    }
    val nav = Navigator(stack)
    BackHandler(enabled = stack.size > 1) { nav.back() }

    Box(Modifier.fillMaxSize().background(GlypherColors.Black).systemBarsPadding()) {
        AnimatedContent(
            targetState = stack.size to stack.last(),
            transitionSpec = {
                val forward = targetState.first >= initialState.first
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { it / 5 * dir } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 5 * dir } + fadeOut(tween(160)))
            },
            label = "nav",
        ) { (_, route) ->
            when {
                route == Routes.HOME -> HomeScreen(runtime, nav)
                route.startsWith("context/") -> ContextScreen(runtime, GlyphContext.valueOf(route.removePrefix("context/")), nav)
                route == Routes.STUDIO -> StudioScreen(runtime, nav)
                route.startsWith("studio/new/") ->
                    StudioScreen(runtime, nav, newCategory = dev.glypher.core.model.SceneCategory.valueOf(route.removePrefix("studio/new/")))
                route.startsWith("studio/edit/") -> StudioScreen(runtime, nav, openSceneId = route.removePrefix("studio/edit/"))
                route == Routes.SIMULATOR -> SimulatorScreen(runtime, nav)
                route == Routes.PRIORITY -> RulesScreen(runtime, nav)
                route == Routes.SETTINGS -> SettingsScreen(runtime, nav)
            }
        }
    }
}
