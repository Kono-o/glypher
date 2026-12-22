package dev.glypher.app.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors as C

@Composable
fun SearchField(hint: String, value: String, modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        value, change, modifier,
        singleLine = true, shape = CircleShape, placeholder = { Text(hint) },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = C.Card, unfocusedContainerColor = C.Card,
            focusedIndicatorColor = C.Black, unfocusedIndicatorColor = C.Black,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        trailingIcon = { if (value.isNotEmpty()) IconTap("Clear search", { change("") }) { Text("×") } },
    )
}

/**
 * Which part of a page is showing. Plain words with the bottom bar's red dot under the current one,
 * so they never look like the buttons and settings below them.
 */
@Composable
fun Choices(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 6.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val ink by animateColorAsState(if (on) C.White else C.Faint, tween(160), label = "tab")
            Column(
                Modifier.clip(CircleShape).selectable(on, role = Role.Tab) { select(index) }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, softWrap = false)
                Box(Modifier.padding(top = 5.dp).size(5.dp).background(if (on) C.Red else Color.Transparent, CircleShape))
            }
        }
    }
}

/**
 * One value out of a few, for a setting. Short lists are one track with a sliding thumb across the
 * whole width; lists that don't fit become a row of pills to scroll.
 */
@Composable
fun <T> Segments(options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) {
    val style = MaterialTheme.typography.bodyLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val widest = remember(options.map { it.first }) { options.maxOf { measurer.measure(it.first, style, maxLines = 1, softWrap = false).size.width } }
        val cell = (maxWidth - 8.dp) / options.size
        val fits = with(LocalDensity.current) { widest.toDp() } + 16.dp <= cell
        if (!fits) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (label, v) -> Pill(label, selected = v == selected) { onSelect(v) } }
            }
        } else {
            val at = options.indexOfFirst { it.second == selected }
            Box(Modifier.fillMaxWidth().height(48.dp).background(LocalPillFill.current, CircleShape).padding(4.dp)) {
                if (at >= 0) {
                    val x by animateDpAsState(cell * at, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f), label = "thumb")
                    Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(cell).fillMaxHeight().background(C.White, CircleShape))
                }
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    options.forEachIndexed { i, (label, v) ->
                        val ink by animateColorAsState(if (i == at) C.Black else C.White, tween(160), label = "segment")
                        Box(Modifier.width(cell).fillMaxHeight().clip(CircleShape).selectable(i == at, role = Role.RadioButton) { onSelect(v) }, contentAlignment = Alignment.Center) {
                            Text(label, style = style, color = ink, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/** A row in a group: the setting's name, and its values under it. */
@Composable
fun <T> ChoiceRow(shape: Shape, title: String, options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) {
    RowSurface(shape, onClick = null) {
        CompositionLocalProvider(LocalPillFill provides C.Outline) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = C.White, modifier = Modifier.padding(bottom = 4.dp))
                Segments(options, selected, onSelect)
            }
        }
    }
}

/** One thing to do, for [Tiles]. */
class Deed(val label: String, val enabled: Boolean = true, val run: () -> Unit)

/** A keypad of actions: equal tiles in rows, so nothing hides past the edge and fingers learn the places. */
@Composable
fun Tiles(deeds: List<Deed>, columns: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        deeds.chunked(columns).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { deed ->
                    Box(
                        Modifier.weight(1f).press(RoundedCornerShape(14.dp), LocalPillFill.current, enabled = deed.enabled, onClick = deed.run).heightIn(min = 50.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(deed.label, style = MaterialTheme.typography.bodyMedium, color = if (deed.enabled) C.White else C.Faint, textAlign = TextAlign.Center) }
                }
                // The last row keeps the same tile width.
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
