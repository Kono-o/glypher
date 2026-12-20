package dev.glypher.app.ui.settings

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.glypher.app.BuildConfig
import dev.glypher.app.R
import dev.glypher.app.ui.ChevronIcon
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.update.Updater

private const val AUTHOR = "Kono-o"

private fun Context.browse(url: String) {
    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: android.content.ActivityNotFoundException) { /* no browser on this phone */ }
}

@Composable
internal fun GitHubIcon() = Image(painterResource(R.drawable.ic_github), null, Modifier.size(26.dp))

/** Who made it, where it lives, and the small print. */
@Composable
internal fun About() {
    val context = LocalContext.current
    Group(listOf<@Composable (Shape) -> Unit>(
        { shape ->
            RowSurface(shape, onClick = { context.browse("https://github.com/$AUTHOR") }) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(76.dp).background(GlypherColors.Black, CircleShape), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.arya), "Arya's profile picture", Modifier.size(66.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Made by Arya", style = MaterialTheme.typography.headlineSmall, color = GlypherColors.White)
                        Text("@$AUTHOR", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
                    }
                    ChevronIcon()
                }
            }
        },
        { shape -> NavRow(shape, "Source code", "Free and open, on GitHub", leading = { GitHubIcon() }) { context.browse(Updater.PAGE) } },
        { shape -> NavRow(shape, "Report a problem", "Or ask for something new") { context.browse("${Updater.PAGE}/issues") } },
        { shape ->
            RowSurface(shape, onClick = null) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("GLYPHER ${BuildConfig.VERSION_NAME}", style = DotStyle.copy(fontSize = 18.sp), color = GlypherColors.White)
                    Text(
                        "Uses Nothing's Glyph Matrix SDK under Nothing's licence and the typefaces already on your phone. “Nothing” and “Glyph” are trademarks of " +
                            "Nothing Technology Limited; Glypher is not affiliated with Nothing.",
                        Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
                    )
                }
            }
        },
    ))
}
