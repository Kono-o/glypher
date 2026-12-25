package dev.glypher.core.rules

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.WhoRule
import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconRuleTest {
    private val notification = Rule("n", "Notification", OnEvent(EventKey.NOTIFICATION), RuleAction("signal", mode = DisplayMode.OVERLAY))
    private val ringing = Rule("c", "Call", WhileContext(ContextKey.CALL_RINGING), RuleAction("ring"))

    private fun show(profile: Profile, snapshot: ContextSnapshot = ContextSnapshot(), vararg events: ContextEvent): Display? =
        RuleEngine().evaluate(profile.expanded(), snapshot, events.toList(), emptySet(), EngineState(), 1_000).decision.base

    private fun message(app: String) = ContextEvent(EventKey.NOTIFICATION, 1_000, sourcePackage = app, dismissKey = "k")

    @Test fun `show which app turns the usual glyph into an intro for the sender's icon`() {
        val profile = Profile("p", "P", null, listOf(notification), appIcons = true)
        val action = profile.expanded().rules.single().action
        assertEquals("signal", action.enterSceneId)
        assertEquals(IconIds.THEIRS, action.sceneId)
        assertEquals("an intro only plays when the rule takes over", DisplayMode.TAKEOVER, action.mode)
        val shown = show(profile, events = arrayOf(message("com.chat")))!!
        assertEquals("com.chat", shown.app)
        assertEquals("icon.com.chat", IconIds.resolve(shown.sceneId, shown.app) { true })
    }

    @Test fun `a rule already set to the icon doesn't play it twice`() {
        val own = Rule("n", "Notification", OnEvent(EventKey.NOTIFICATION), RuleAction(IconIds.THEIRS))
        assertEquals(null, Profile("p", "P", null, listOf(own), appIcons = true).expanded().rules.single().action.enterSceneId)
    }

    @Test fun `switched off, nothing changes`() {
        val profile = Profile("p", "P", null, listOf(notification))
        assertEquals(profile, profile.expanded())
    }

    @Test fun `a person's own picture still wins over the app's icon`() {
        val rule = WhoRule("w", apps = listOf("com.chat"), messageSceneId = "cat")
        val profile = Profile("p", "P", null, listOf(notification), who = listOf(rule), appIcons = true)
        assertEquals("cat", show(profile, events = arrayOf(message("com.chat")))!!.sceneId)
    }

    @Test fun `a caller's app is known while it rings`() {
        val snapshot = ContextSnapshot(active = setOf(ContextKey.CALL_RINGING), values = mapOf("call.app" to "com.chat"))
        assertEquals("com.chat", show(Profile("p", "P", null, listOf(ringing)), snapshot)!!.app)
    }

    @Test fun `an unknown app keeps the stand-in`() {
        assertEquals(IconIds.THEIRS, IconIds.resolve(IconIds.THEIRS, "com.gone") { false })
        assertEquals(IconIds.THEIRS, IconIds.resolve(IconIds.THEIRS, null) { true })
    }
}
