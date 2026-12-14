package dev.glypher.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import dev.glypher.app.ui.home.HomeScreen
import dev.glypher.app.ui.rules.RulesScreen
import dev.glypher.app.ui.settings.SettingsScreen
import dev.glypher.app.ui.studio.StudioScreen
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime

private enum class Tab(val label: String, val iconPath: String) {
    HOME("Home", "M12,3a9,9 0 1,0 0.01,0z M12,9a3,3 0 1,0 0.01,0z"),
    STUDIO("Studio", "M4,4h4v4h-4z M10,4h4v4h-4z M16,4h4v4h-4z M4,10h4v4h-4z M16,10h4v4h-4z M4,16h4v4h-4z M10,16h4v4h-4z M16,16h4v4h-4z"),
    RULES("Rules", "M4,5h16v2h-16z M4,11h12v2h-12z M4,17h8v2h-8z"),
    SETTINGS("Settings", "M11,2h2v4h-2z M11,18h2v4h-2z M2,11h4v2h-4z M18,11h4v2h-4z M12,8a4,4 0 1,0 0.01,0z"),
}

private fun Tab.icon(): ImageVector = ImageVector.Builder(
    name = label, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(PathParser().parsePathString(iconPath).toNodes(), fill = SolidColor(Color.White)).build()

@Composable
fun GlypherRoot(runtime: GlypherRuntime) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    Scaffold(
        containerColor = GlypherColors.Black,
        bottomBar = {
            NavigationBar(containerColor = GlypherColors.Black) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon(), contentDescription = null) },
                        label = { Text(t.label.uppercase()) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GlypherColors.Black,
                            indicatorColor = GlypherColors.White,
                            unselectedIconColor = GlypherColors.Muted,
                            selectedTextColor = GlypherColors.White,
                            unselectedTextColor = GlypherColors.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            Tab.HOME -> HomeScreen(runtime, modifier)
            Tab.STUDIO -> StudioScreen(runtime, modifier)
            Tab.RULES -> RulesScreen(runtime, modifier)
            Tab.SETTINGS -> SettingsScreen(runtime, modifier)
        }
    }
}
