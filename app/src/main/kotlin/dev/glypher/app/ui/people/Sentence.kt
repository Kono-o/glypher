package dev.glypher.app.ui.people

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Scene
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.WhoRule
import dev.glypher.core.render.RenderContext

/** The glyph the user chose for notifications in Events: what a rule's messages play unless it has its own. */
internal fun usualSignal(profile: Profile?): String? =
    profile?.rules?.firstOrNull { it.trigger == OnEvent(EventKey.NOTIFICATION) && !it.id.startsWith(WhoRule.PREFIX) }?.action?.sceneId

/** The glyph [id] as this rule would show it: "their app's icon" becomes its first app's. */
internal fun WhoRule.shown(id: String?, scenes: Map<String, Scene>): Scene? = id?.let { scenes[IconIds.resolve(it, allApps.firstOrNull()) { icon -> icon in scenes }] }

/**
 * The whole rule as one sentence, the way Nothing's Essential Notifications put it: "When **Sam** sends me
 * a message from [WhatsApp] mentioning **Anything**, [animation] then [picture] will light up." What
 * the user chose is white, the glue grey, and apps and glyphs sit in the line as pictures.
 */
@Composable
internal fun RuleSentence(rule: WhoRule, usual: String?, t: Long, ctx: RenderContext, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val scenes = LocalScenes.current.associateBy { it.id }
    val appNames = rule.allApps.map { rememberAppFace(it)?.name ?: "…" }
    val inline = HashMap<String, InlineTextContent>()
    val size = 1.55.em
    val px = with(LocalDensity.current) { (style.fontSize.value * 1.55f).dp * fontScale }
    fun place(key: String, content: @Composable () -> Unit) {
        inline[key] = InlineTextContent(Placeholder(size, size, PlaceholderVerticalAlign.TextCenter)) {
            Box(Modifier.fillMaxSize().padding(1.dp), contentAlignment = Alignment.Center) { content() }
        }
    }
    val text: AnnotatedString = buildAnnotatedString {
        fun grey(s: String) = withStyle(SpanStyle(color = GlypherColors.Muted)) { append(s) }
        fun white(s: String) = withStyle(SpanStyle(color = GlypherColors.White)) { append(s) }
        fun glyph(id: String?) {
            val key = "glyph:${length}"
            val scene = rule.shown(id, scenes)
            place(key) { ScenePreview(scene, t, ctx, px) }
            appendInlineContent(key, scene?.name ?: "glyph")
        }
        fun apps() {
            if (rule.allApps.isEmpty()) { white("any app"); return }
            rule.allApps.forEachIndexed { i, app ->
                if (i > 0) grey(if (i == rule.allApps.lastIndex) " or " else " ")
                val key = "app:$app"
                place(key) { AppIcon(app, (px.value * 0.9f).toInt()) }
                appendInlineContent(key, appNames[i])
            }
        }
        val who = if (rule.names.isEmpty()) "Anyone" else few(rule.names, "or")
        val messages = rule.messageSceneId != null || rule.signalSceneId != null
        grey("When "); white(who)
        if (messages || rule.callSceneId == null) {
            grey(" sends me a message from "); apps()
            grey(" mentioning "); white(if (rule.words.isEmpty()) "Anything" else few(rule.words.map { "“$it”" }, "or"))
            if (messages) {
                grey(", "); glyph(rule.signalSceneId ?: usual)
                if (rule.messageSceneId != null) {
                    grey(" then "); glyph(rule.messageSceneId)
                    grey(if (rule.stay) " will light up until I've seen it" else " will light up")
                } else grey(" will light up")
            } else grey(", choose what lights up")
        }
        if (rule.callSceneId != null) {
            if (messages) grey(". When they call") else { grey(" calls me from "); apps() }
            grey(", "); glyph(rule.callSceneId); grey(" will ring")
        }
        grey(".")
    }
    Text(text, modifier, style = style, inlineContent = inline, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}
