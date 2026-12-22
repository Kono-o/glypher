package dev.glypher.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.connect.AppScreen
import dev.glypher.app.ui.connect.ConnectScreen
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppValue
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
import dev.glypher.app.ui.hub.FilesScreen
import dev.glypher.app.ui.hub.HubScreen
import dev.glypher.app.ui.hub.LightsScreen
import dev.glypher.app.ui.hub.NothingLight
import dev.glypher.app.ui.hub.rememberLights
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
    const val HUB = "hub"
    const val LIGHTS = "lights"
    const val FILES = "files"
    const val CONNECT = "connect"
    fun app(owner: String) = "connect/$owner"
    /** A new glyph for a project, or for one event of an app ("-" = none in particular). */
    fun studioFor(owner: String, event: String?) = "studio/for/$owner/${event ?: "-"}"
    fun context(c: GlyphEvent) = "context/${c.key}"
    const val NEW_RULE = "rule/new"
    fun studioNew(category: dev.glypher.core.model.SceneCategory) = "studio/new/${category.name}"
    fun studioEdit(sceneId: String) = "studio/edit/$sceneId"
}

class Navigator(private val stack: MutableList<String>, private val onLeave: () -> Unit = {}) {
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
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onLeave() }
}

internal val LocalScenes = compositionLocalOf<List<Scene>> { emptyList() }

@Composable
fun GlypherRoot(runtime: GlypherRuntime) {
    GlypherShell(runtime) { Navigation(runtime) }
}

/** A value of a connected app or project, as Studio offers it. */
class AppValueRef(val owner: String, val value: AppValue, app: String) {
    /** Its full name inside templates, without braces. */
    val name = AppIds.value(owner, value)
    val label = "$app: ${value.name.ifBlank { value.id }}"
    val tokens = if (value.kind == AppValue.Kind.TIMER) listOf(label to "{$name}", "$label, seconds" to "{$name.seconds}") else listOf(label to "{$name}")
    /** What a gauge shows, and the range it covers. */
    val gauge = when (value.kind) { AppValue.Kind.TIMER -> "{$name.left}"; AppValue.Kind.NUMBER -> "{$name}"; AppValue.Kind.TEXT -> null }
    val range = if (value.kind == AppValue.Kind.NUMBER) value.min.toInt().toString() to value.max.toInt().toString() else "0" to "100"
}

internal val LocalAppValues = compositionLocalOf<List<AppValueRef>> { emptyList() }

/** What every screen needs around it, in the app itself and in pages opened from other apps. */
@Composable
fun GlypherShell(runtime: GlypherRuntime, content: @Composable () -> Unit) {
    // Keep the library populated across route changes so lazy lists can restore their positions.
    val library = remember(runtime) { runtime.library.scenes.flowOn(Dispatchers.Default) }
    val scenes by library.collectAsStateWithLifecycle(emptyList())
    val apps by runtime.packs.apps.collectAsStateWithLifecycle()
    val values = remember(apps) {
        ConnectedEvent.names = apps.mapValues { it.value.pack.name.ifBlank { it.key } }
        apps.values.filter { it.isOn }.sortedBy { !it.isProject }.flatMap { a -> a.pack.values.map { AppValueRef(a.owner, it, a.pack.name) } }
    }
    CompositionLocalProvider(LocalScenes provides scenes, LocalAppValues provides values, LocalContentColor provides GlypherColors.White, content = content)
}

/** Something of Nothing's plays over Glypher, and the user hasn't looked at the page about it yet. */
@Composable
private fun rememberHubBadge(runtime: GlypherRuntime): Boolean {
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(null)
    return settings?.lightsSeen == false && rememberLights().values.any { it == NothingLight.State.ON }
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
                // Pages grow in from the centre and fade; going back, the page shrinks away into the one below.
                val forward = targetState.first >= initialState.first
                if (forward) (androidx.compose.animation.scaleIn(tween(240), initialScale = 0.94f) + fadeIn(tween(200))) togetherWith fadeOut(tween(140))
                else fadeIn(tween(200)) togetherWith (androidx.compose.animation.scaleOut(tween(220), targetScale = 0.94f) + fadeOut(tween(160)))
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
                    route == Routes.CONNECT -> ConnectScreen(runtime, nav)
                    route.startsWith("connect/") -> AppScreen(runtime, route.removePrefix("connect/"), nav)
                    route.startsWith("studio/for/") -> route.removePrefix("studio/for/").split('/').let { (owner, event) ->
                        StudioScreen(runtime, nav, newCategory = dev.glypher.core.model.SceneCategory.GENERAL, forApp = owner, forEvent = event.takeIf { it != "-" })
                    }
                    route.startsWith("studio/new/") ->
                        StudioScreen(runtime, nav, newCategory = dev.glypher.core.model.SceneCategory.valueOf(route.removePrefix("studio/new/")))
                    route.startsWith("studio/edit/") -> StudioScreen(runtime, nav, openSceneId = route.removePrefix("studio/edit/"))
                    route == Routes.SIMULATOR -> SimulatorScreen(runtime, nav)
                    route == Routes.FLOW -> FlowScreen(runtime, nav)
                    route == Routes.HUB -> HubScreen(runtime, nav)
                    route == Routes.LIGHTS -> LightsScreen(runtime, nav)
                    route == Routes.FILES -> FilesScreen(runtime, nav)
                }
            }
        }
        if (nav.current in tabs) Dock(nav, badge = rememberHubBadge(runtime))
    }
}
