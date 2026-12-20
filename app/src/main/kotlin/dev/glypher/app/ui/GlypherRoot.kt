package dev.glypher.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.core.model.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.glypher.app.ui.context.ContextScreen
import dev.glypher.app.ui.context.NewRuleScreen
import dev.glypher.app.ui.home.HomeScreen
import dev.glypher.app.ui.people.PeopleScreen
import dev.glypher.app.ui.people.WhoScreen
import dev.glypher.app.ui.toys.ToyScreen
import dev.glypher.app.ui.toys.ToysScreen
import dev.glypher.app.ui.update.Celebration
import dev.glypher.app.ui.update.UpdateScreen
import dev.glypher.app.ui.update.UpdatePrompt
import dev.glypher.app.update.Updater
import dev.glypher.app.ui.flow.FlowScreen
import dev.glypher.app.ui.settings.SettingsScreen
import dev.glypher.app.ui.simulator.SimulatorScreen
import dev.glypher.app.ui.studio.StudioScreen
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime

/** Screens are plain route strings so the back stack survives rotation. */
object Routes {
    const val TOYS = "toys"
    const val PEOPLE = "people"
    fun who(id: String) = "people/$id"
    const val UPDATE = "update"
    fun toy(id: String) = "toy/$id"
    const val HOME = "home"
    const val STUDIO = "studio"
    const val SIMULATOR = "simulator"
    const val FLOW = "flow"
    const val SETTINGS = "settings"
    fun context(c: GlyphEvent) = "context/${c.key}"
    const val NEW_RULE = "rule/new"
    fun studioNew(category: dev.glypher.core.model.SceneCategory) = "studio/new/${category.name}"
    fun studioEdit(sceneId: String) = "studio/edit/$sceneId"
}

class Navigator(private val stack: MutableList<String>) {
    val current: String get() = stack.last()
    val depth: Int get() = stack.size
    fun go(route: String) { if (route != current) stack.add(route) }
    /** Opens [route] in place of the current screen, so going back skips it. */
    fun replace(route: String) { stack[stack.lastIndex] = route }
    fun tab(route: String) {
        if (route == current) return
        while (stack.size > 1) back()
        go(route)
    }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

internal val LocalScenes = compositionLocalOf<List<Scene>> { emptyList() }

@Composable
fun GlypherRoot(runtime: GlypherRuntime) {
    // Keep the library populated across route changes so lazy lists can restore their positions.
    val library = remember(runtime) { runtime.library.scenes.flowOn(Dispatchers.Default) }
    val scenes by library.collectAsStateWithLifecycle(emptyList())
    CompositionLocalProvider(LocalScenes provides scenes, LocalContentColor provides GlypherColors.White) {
        Navigation(runtime)
    }
}

@Composable
private fun Navigation(runtime: GlypherRuntime) {
    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { mutableStateListOf(*it.toTypedArray()) })) {
        mutableStateListOf(Routes.HOME)
    }
    val nav = Navigator(stack)
    BackHandler(enabled = stack.size > 1) { nav.back() }
    val updater = LocalContext.current.let { remember { Updater.get(it) } }
    LaunchedEffect(Unit) {
        updater.justUpdatedFrom()?.let { from -> Celebration.from = from; nav.go(Routes.UPDATE) }
    }
    LifecycleResumeEffect(updater) {
        if (nav.current != Routes.UPDATE) updater.checkQuietly()
        onPauseOrDispose {}
    }
    if (nav.current == Routes.HOME) UpdatePrompt(updater, nav)

    val saved = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().background(GlypherColors.Black).systemBarsPadding().imePadding()) {
        AnimatedContent(
            modifier = Modifier.weight(1f),
            targetState = stack.size to stack.last(),
            transitionSpec = {
                if (targetState.second in tabs && initialState.second in tabs) {
                    return@AnimatedContent fadeIn(tween(180)) togetherWith fadeOut(tween(100))
                }
                val forward = targetState.first >= initialState.first
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(260)) { it / 5 * dir } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 5 * dir } + fadeOut(tween(160)))
            },
            label = "nav",
        ) { (_, route) ->
            saved.SaveableStateProvider(route) {
                when {
                    route == Routes.PEOPLE -> PeopleScreen(runtime, nav)
                    route.startsWith("people/") -> WhoScreen(runtime, route.removePrefix("people/"), nav)
                    route == Routes.TOYS -> ToysScreen(runtime, nav)
                    route.startsWith("toy/") -> ToyScreen(runtime, route.removePrefix("toy/"), nav)
                    route == Routes.UPDATE -> UpdateScreen(runtime, nav)
                    route == Routes.HOME -> HomeScreen(runtime, nav)
                    route.startsWith("context/") -> ContextScreen(runtime, route.removePrefix("context/"), nav)
                    route == Routes.NEW_RULE -> NewRuleScreen(runtime, nav)
                    route == Routes.STUDIO -> StudioScreen(runtime, nav)
                    route.startsWith("studio/new/") ->
                        StudioScreen(runtime, nav, newCategory = dev.glypher.core.model.SceneCategory.valueOf(route.removePrefix("studio/new/")))
                    route.startsWith("studio/edit/") -> StudioScreen(runtime, nav, openSceneId = route.removePrefix("studio/edit/"))
                    route == Routes.SIMULATOR -> SimulatorScreen(runtime, nav)
                    route == Routes.FLOW -> FlowScreen(runtime, nav)
                    route == Routes.SETTINGS -> SettingsScreen(runtime, nav)
                }
            }
        }
        if (nav.current in tabs) Dock(nav)
    }
}
