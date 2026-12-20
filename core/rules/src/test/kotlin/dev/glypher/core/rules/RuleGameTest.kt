package dev.glypher.core.rules

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.WhileContext
import org.junit.Test
import org.junit.Assert.assertEquals

class RuleGameTest {
    private val down = Rule("down", "Face down", WhileContext(ContextKey.FACE_DOWN), RuleAction("x", toyId = "snake"))
    private val shake = Rule("shake", "Shake", OnEvent(EventKey.SHAKE_SIDEWAYS), RuleAction("x", toyId = "dice"))
    private val plain = Rule("plain", "Plain", OnEvent(EventKey.SHAKE_UP_DOWN), RuleAction("x"))
    private val rules = listOf(down, shake, plain)

    @Test fun heldRuleKeepsItsGameWhileItLasts() {
        val g = RuleGame()
        assertEquals(RuleGame.Step.Open("snake"), g.step(rules, "down", null, false, true, 0))
        assertEquals(RuleGame.Step.Stay, g.step(rules, "down", "snake", true, true, 60_000))
        assertEquals(RuleGame.Step.Close, g.step(rules, null, "snake", false, true, 61_000))
    }

    @Test fun eventRulePlaysOneRound() {
        val g = RuleGame(keepAfterMs = 4_000)
        assertEquals(RuleGame.Step.Open("dice"), g.step(rules, "shake", null, false, true, 0))
        // The event's own moment is over long before the round is.
        assertEquals(RuleGame.Step.Stay, g.step(rules, null, "dice", false, true, 2_000))
        assertEquals(RuleGame.Step.Stay, g.step(rules, null, "dice", true, true, 10_000))
        assertEquals(RuleGame.Step.Close, g.step(rules, null, "dice", true, true, 14_000))
    }

    @Test fun neverReplacesWhatTheUserOpenedOrStartsWhenNotAllowed() {
        val g = RuleGame()
        assertEquals(RuleGame.Step.Stay, g.step(rules, "down", "maze", false, true, 0))
        assertEquals(RuleGame.Step.Stay, g.step(rules, "shake", null, false, false, 1))
        assertEquals(RuleGame.Step.Stay, g.step(rules, "plain", null, false, true, 2))
    }

    @Test fun leavesAGameTheUserClosedOrSwapped() {
        val g = RuleGame()
        g.step(rules, "down", null, false, true, 0)
        assertEquals(RuleGame.Step.Stay, g.step(rules, "down", "maze", false, true, 1_000))
        assertEquals(RuleGame.Step.Stay, g.step(rules, null, "maze", false, true, 2_000))
        assertEquals(null, g.running)
    }

    @Test fun nothingRunsForever() {
        val g = RuleGame(longestMs = 10_000)
        g.step(rules, "down", null, false, true, 0)
        assertEquals(RuleGame.Step.Close, g.step(rules, "down", "snake", false, true, 10_000))
    }
}
