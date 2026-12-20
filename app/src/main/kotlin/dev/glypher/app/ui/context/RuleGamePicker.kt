package dev.glypher.app.ui.context

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.RadioRow
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.toys.ToyDemo
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Rule
import dev.glypher.core.toys.Shelf
import dev.glypher.core.toys.ToyBox

/** A rule can start a game (or any toy) as well as show its glyph. */
@Composable
internal fun RuleGameRow(rule: Rule, update: ((Rule) -> Rule) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val toy = rule.action.toyId?.let(ToyBox::byId)
    SectionHeader("Start a game")
    Group(listOf { shape -> NavRow(shape, toy?.name ?: "No game", toy?.how ?: "Just show the glyph", leading = toy?.let { { ToyDemo(it, 44.dp) } }) { picking = true } })
    Text(
        when {
            toy == null -> "Pick a game, toy or tool to start on the matrix when this rule happens."
            rule.trigger is OnEvent -> "Plays one round, then goes back a few seconds after it's over. Only while Glypher is the Always-on Glyph Toy."
            else -> "Plays for as long as this lasts. Only while Glypher is the Always-on Glyph Toy."
        },
        Modifier.padding(horizontal = 24.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
    )
    if (picking) GamePickerDialog(rule.action.toyId, { picking = false }) { id -> update { it.copy(action = it.action.copy(toyId = id)) }; picking = false }
}

@Composable
private fun GamePickerDialog(chosen: String?, onClose: () -> Unit, pick: (String?) -> Unit) = FullDialog(onClose) {
    Page("Start a game", onClose, actions = { Pill("Done", primary = true, onClick = onClose) }) {
        item("none") {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                RadioRow(groupShape(0, 1), "No game", "Just show the glyph", chosen == null, leading = {}) { pick(null) }
            }
        }
        // Games first: they're what a rule most often wants.
        listOf(Shelf.GAME, Shelf.PLAY, Shelf.TOOL).forEach { shelf ->
            val toys = ToyBox.all.filter { it.shelf == shelf }
            item("h.$shelf") { SectionHeader(shelf.title) }
            itemsIndexed(toys, key = { _, t -> t.id }) { i, t ->
                Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                    RadioRow(groupShape(i, toys.size), t.name, t.how, t.id == chosen, leading = { ToyDemo(t, 52.dp) }) { pick(t.id) }
                }
            }
        }
    }
}
