package dev.glypher.app.ui.flow

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.GripIcon
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.rules.RuleStatus
import dev.glypher.engine.GlypherRuntime

/** State of one drag: the working order, and how far the held row is from its slot. */
private class Reorder(val list: LazyListState) {
    var order by mutableStateOf<List<Rule>>(emptyList())
    var held by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)

    /** Swaps the held row with whatever its middle is over. Returns true when the order changed. */
    fun settle(): Boolean {
        val id = held ?: return false
        val items = list.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == id } ?: return false
        val middle = me.offset + offset + me.size / 2f
        val over = items.firstOrNull { it.key != id && it.key != "intro" && middle >= it.offset && middle <= it.offset + it.size } ?: return false
        val from = order.indexOfFirst { it.id == id }
        val to = order.indexOfFirst { it.id == over.key }
        if (from < 0 || to < 0) return false
        val newTop = if (to > from) over.offset + over.size - me.size else over.offset
        // Keep the viewport still: without this the list follows its first visible row.
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        offset += me.offset - newTop
        return true
    }
}

/** Every rule, top wins. Drag a row by its grip to change what covers what. */
@Composable
internal fun OrderList(runtime: GlypherRuntime, profile: Profile, save: (Profile) -> Unit, nav: Navigator) {
    val scenes = LocalScenes.current
    val names = remember(scenes) { scenes.associate { it.id to it.name } }
    val director by runtime.director.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    val drag = remember(list) { Reorder(list) }
    val latest by rememberUpdatedState(profile)
    val store by rememberUpdatedState(save)

    LaunchedEffect(profile.rules) { if (drag.held == null) drag.order = profile.rules }
    // Holding a row near the top or bottom edge scrolls the list under it.
    LaunchedEffect(drag.held) {
        while (drag.held != null) {
            withFrameMillis { }
            val info = list.layoutInfo
            val me = info.visibleItemsInfo.firstOrNull { it.key == drag.held } ?: continue
            val top = me.offset + drag.offset
            val speed = when {
                top < info.viewportStartOffset + 24 -> -14f
                top + me.size > info.viewportEndOffset - 24 -> 14f
                else -> 0f
            }
            if (speed != 0f) {
                drag.offset += list.scrollBy(speed)
                drag.settle()
            }
        }
    }

    val shown = drag.order.ifEmpty { profile.rules }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp)) {
        item("intro") {
            Text(
                "When several events happen at once, the highest one shows. Drag the dots to reorder.",
                Modifier.padding(horizontal = 8.dp).padding(bottom = 14.dp),
                style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        itemsIndexed(shown, key = { _, r -> r.id }) { index, rule ->
            val held = drag.held == rule.id
            val status = director.trace.firstOrNull { it.ruleId == rule.id }?.status
            val event = GlyphEvent.of(profile, rule)
            fun move(to: Int): Boolean { store(latest.moveRule(rule.id, to)); return true }
            Box(
                Modifier.padding(vertical = 2.dp)
                    .then(if (held) Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset; scaleX = 1.02f; scaleY = 1.02f; shadowElevation = 24f } else Modifier.animateItem())
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction("Move up") { move(index - 1) },
                            CustomAccessibilityAction("Move down") { move(index + 1) },
                            CustomAccessibilityAction("Move to top") { move(0) },
                            CustomAccessibilityAction("Move to bottom") { move(Int.MAX_VALUE) },
                        )
                    },
            ) {
                RowSurface(RoundedCornerShape(20.dp), onClick = event?.let { m -> { nav.go(Routes.context(m)) } }) {
                    Box(
                        Modifier.size(44.dp).semantics { contentDescription = "Drag to reorder ${rule.name}" }.pointerInput(rule.id) {
                            detectDragGestures(
                                onDragStart = {
                                    drag.order = latest.rules
                                    drag.offset = 0f
                                    drag.held = rule.id
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    val to = drag.order.indexOfFirst { it.id == rule.id }
                                    drag.held = null
                                    if (to >= 0) store(latest.moveRule(rule.id, to))
                                },
                                onDragCancel = { drag.held = null; drag.order = latest.rules },
                            ) { change, by ->
                                change.consume()
                                drag.offset += by.y
                                if (drag.settle()) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { GripIcon(if (held) GlypherColors.White else GlypherColors.Muted) }
                    Text("${index + 1}", Modifier.widthIn(min = 38.dp), style = DotStyle, color = if (rule.enabled) GlypherColors.White else GlypherColors.Faint)
                    Column(Modifier.weight(1f)) {
                        Text(rule.name, style = MaterialTheme.typography.titleMedium, color = if (rule.enabled) GlypherColors.White else GlypherColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val glyph = names[rule.action.sceneId] ?: "No glyph"
                        Text(if (rule.action.mode == DisplayMode.OVERLAY) "$glyph · plays on top" else glyph, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val note = when (status) {
                            RuleStatus.SHOWING -> "● SHOWING"
                            RuleStatus.ACTIVE_HIDDEN -> "COVERED"
                            RuleStatus.COOLDOWN -> "COOLING DOWN"
                            else -> null
                        }
                        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = if (status == RuleStatus.SHOWING) GlypherColors.Red else GlypherColors.Faint)
                    }
                    Spacer(Modifier.width(10.dp))
                    NothingSwitch(rule.enabled, { on -> store(latest.setEnabled(rule.id, on)) })
                }
            }
        }
    }
}
