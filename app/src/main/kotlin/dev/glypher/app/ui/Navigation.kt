package dev.glypher.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors as C

internal val tabs = mapOf(
    Routes.HOME to "Home", Routes.TOYS to "Toys",
    Routes.STUDIO to "Studio", Routes.HUB to "Hub",
)

@Composable
internal fun Dock(nav: Navigator, badge: Boolean = false) {
    Row(Modifier.fillMaxWidth().background(C.Card).selectableGroup()) {
        tabs.forEach { (route, title) ->
            val active = nav.current == route
            val ink = if (active) C.White else C.Muted
            Column(
                Modifier.weight(1f).selectable(active, role = Role.Tab) { nav.tab(route) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val news = badge && route == Routes.HUB
                Canvas(Modifier.size(24.dp).semantics { if (news) contentDescription = "Something to look at" }) {
                    val u = size.width / 24
                    val line = Stroke(1.7f * u, cap = StrokeCap.Round)
                    fun segment(x: Int, y: Int, a: Int, b: Int) =
                        drawLine(ink, Offset(x*u, y*u), Offset(a*u, b*u), line.width, StrokeCap.Round)
                    when (route) {
                        Routes.HOME -> for (i in -2..2) for (j in -2..2) {
                            if (i*i + j*j <= 5) drawCircle(ink, 1.35f*u, center + Offset(i*4*u, j*4*u))
                        }
                        // A die showing five.
                        Routes.TOYS -> {
                            drawRoundRect(ink, Offset(3*u, 3*u), Size(18*u, 18*u), CornerRadius(4.5f*u), style = line)
                            for ((x, y) in listOf(8 to 8, 16 to 8, 12 to 12, 8 to 16, 16 to 16)) drawCircle(ink, 1.5f*u, Offset(x*u, y*u))
                        }
                        Routes.STUDIO -> {
                            segment(3,21,5,15); segment(5,15,17,3); segment(17,3,21,7)
                            segment(21,7,9,19); segment(9,19,3,21); segment(14,6,18,10)
                        }
                        else -> for (i in 0..2) {
                            val y = 5 + i*7
                            val x = if (i == 1) 8 else 16
                            segment(2,y,x-3,y); segment(x+3,y,22,y)
                            drawCircle(ink, 2.6f*u, Offset(x*u,y*u), style = line)
                        }
                    }
                    // A red "!" on the icon's shoulder, until the page it's about has been opened once.
                    if (news) {
                        val at = Offset(23*u, 2*u)
                        drawCircle(C.Card, 8*u, at)
                        drawCircle(C.Red, 6.5f*u, at)
                        drawLine(C.White, at - Offset(0f, 3*u), at + Offset(0f, .6f*u), 1.8f*u, StrokeCap.Round)
                        drawCircle(C.White, 1.05f*u, at + Offset(0f, 3.3f*u))
                    }
                }
                Text(title, style = MaterialTheme.typography.bodySmall, color = ink)
                Box(Modifier.size(5.dp).background(if (active) C.Red else C.Card, CircleShape))
            }
        }
    }
}
