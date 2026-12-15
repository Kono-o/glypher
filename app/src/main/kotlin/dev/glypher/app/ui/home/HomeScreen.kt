package dev.glypher.app.ui.home

import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.core.render.Presenter
import dev.glypher.core.render.Transitions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.GearIcon
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.LiveBadge
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.MomentGroup
import dev.glypher.app.ui.MomentRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.Tile
import dev.glypher.app.ui.TileGrid
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.setup.SetupSection
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixDrivers
import kotlinx.coroutines.launch

/**
 * Home, laid out like Nothing's Glyph app: big title, the live matrix, a master switch, then a
 * tile per moment (each tile plays the look currently chosen for it), tools and setup.
 */
@Composable
fun HomeScreen(runtime: GlypherRuntime, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val toyBound by runtime.toyBound.collectAsStateWithLifecycle()
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val sceneById = scenes.associateBy { it.id }

    Page(
        title = "Glypher",
        onBack = null,
        actions = { IconTap("Settings", { nav.go(Routes.SETTINGS) }) { GearIcon() } },
    ) {
        item(key = "hero") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixView(director.frame, Modifier.size(232.dp), "Live matrix")
                val p = director.presentation
                val showing = (p.sceneId ?: director.decision?.base?.sceneId)?.let { sceneById[it]?.name }
                // State-machine readout in the dot-matrix face: MOMENT · STAGE, or the hand-over under way.
                val moment = when (p.key) {
                    null -> null
                    "idle" -> GlyphContext.CLOCK.title
                    else -> GlyphContext.entries.firstOrNull { it.ruleId == p.key }?.title
                        ?: profile?.rules?.firstOrNull { it.id == p.key }?.name
                }
                val stage = when (p.phase) {
                    Presenter.Phase.ENTER -> "Intro"
                    Presenter.Phase.EXIT -> "Outro"
                    else -> null
                }
                val readout = listOfNotNull(moment, stage, p.transition?.let { Transitions.label(it) }).joinToString("  ·  ")
                Text(
                    readout.uppercase().ifBlank { " " },
                    style = DotStyle,
                    color = GlypherColors.Muted,
                    modifier = Modifier.padding(top = 18.dp),
                )
                Text(
                    when {
                        !settings.enabled -> "Glypher is switched off"
                        showing == null -> "Nothing to show"
                        else -> showing
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlypherColors.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                val live = settings.enabled && toyBound
                LiveBadge(
                    live = live,
                    text = if (live) "Live on the matrix" else "Preview · not the active toy",
                    modifier = Modifier.padding(top = 12.dp),
                    onClick = if (live) null else ({ MatrixDrivers.openToysManager(context) }),
                )
            }
        }
        item(key = "master") {
            Box(Modifier.padding(top = 28.dp)) {
                Group(listOf { shape ->
                    ToggleRow(shape, "Glypher", "Run your looks and rules", settings.enabled) { on ->
                        scope.launch { runtime.settings.update { it.copy(enabled = on) } }
                    }
                })
            }
        }
        item(key = "moments") {
            SectionHeader(MomentGroup.EVERYDAY.title)
            val everyday = GlyphContext.entries.filter { it.group == MomentGroup.EVERYDAY }
            TileGrid(everyday.size) { i, mod ->
                val c = everyday[i]
                val sceneId = profile?.let(c::sceneId)
                val on = profile?.let(c::isOn) == true
                Tile(
                    title = c.title,
                    subtitle = if (on) sceneById[sceneId]?.name ?: "Missing look" else "Off",
                    modifier = mod,
                    checked = on,
                    onCheckedChange = { v -> profile?.let { active.save(c.setOn(it, v)) } },
                    icon = { ScenePreview(if (on) sceneById[sceneId] else null, t, ctx, 52.dp) },
                    onClick = { nav.go(Routes.context(c)) },
                )
            }
        }
        listOf(MomentGroup.WHILE, MomentGroup.WHEN).forEach { group ->
            item(key = "group-${group.name}") {
                SectionHeader(group.title)
                Group(
                    GlyphContext.entries.filter { it.group == group }.map { c ->
                        { shape: androidx.compose.ui.graphics.Shape ->
                            val sceneId = profile?.let(c::sceneId)
                            val on = profile?.let(c::isOn) == true
                            MomentRow(
                                shape, c.title,
                                if (on) sceneById[sceneId]?.name ?: "Missing look" else "Off · ${c.blurb.lowercase()}",
                                on,
                                { v -> profile?.let { active.save(c.setOn(it, v)) } },
                                leading = { ScenePreview(if (on) sceneById[sceneId] else null, t, ctx, 48.dp) },
                            ) { nav.go(Routes.context(c)) }
                        }
                    },
                )
            }
        }
        item(key = "tools") {
            SectionHeader("Tools")
            val tools = listOf(
                Triple("Studio", "Draw your own looks", Routes.STUDIO),
                Triple("Simulator", "Try any moment now", Routes.SIMULATOR),
                Triple("Priority", "What wins when two happen", Routes.PRIORITY),
            )
            TileGrid(tools.size) { i, mod ->
                val (title, sub, route) = tools[i]
                Tile(title, sub, mod, icon = { ToolGlyph(i) }, onClick = { nav.go(route) })
            }
        }
        item(key = "setup") { SetupSection(runtime) }
        item(key = "footer") {
            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                Text(
                    "Nothing's own lights (ringtones, notifications, flashlight) always win over apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = GlypherColors.Faint,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Tiny dot-matrix glyphs for the tool tiles: a palette, a play button, a ranked list. */
@Composable
private fun ToolGlyph(index: Int) {
    val art = when (index) {
        0 -> listOf("", "", "...#####", "..#.....#", ".#.##....#", ".#.##..#.#", ".#.....##.#", ".#.......#", "..#.....#", "...#####")
        1 -> listOf("", "", "", "....#", "....##", "....###", "....####", "....###", "....##", "....#")
        else -> listOf("", "", "", "..#########", "", "..#######", "", "..#####", "", "..###")
    }
    val frame = Frame.fromRows(List(13) { y -> (art.getOrNull(y) ?: "").padEnd(13, '.').take(13) })
    MatrixView(frame, Modifier.size(52.dp), "Tool")
}
