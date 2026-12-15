package dev.glypher.app.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors

// ---------------------------------------------------------------------------------------------
// Page scaffold: back arrow top-left, actions top-right, big NType82 title, then content.
// Mirrors Nothing's Glyph app and toy picker screens.
// ---------------------------------------------------------------------------------------------

@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize().background(GlypherColors.Black),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item(key = "page-header") {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) IconTap("Back", onBack) { BackIcon() }
                Spacer(Modifier.weight(1f))
                actions()
            }
            Text(
                title,
                style = MaterialTheme.typography.displaySmall,
                color = GlypherColors.White,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 28.dp),
            )
        }
        content()
    }
}

/** Small grey header above a group: "System", "Tools", "Triggers". */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = GlypherColors.Muted,
        modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 12.dp),
    )
}

/** Kept for screens not yet moved to [SectionHeader]. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) = SectionHeader(text, modifier)

// ---------------------------------------------------------------------------------------------
// Grouped lists: items share one rounded block with hairline gaps (big outer corners, small inner).
// ---------------------------------------------------------------------------------------------

private val OUTER = 28.dp
private val INNER = 6.dp

fun groupShape(index: Int, count: Int): Shape = RoundedCornerShape(
    topStart = if (index == 0) OUTER else INNER,
    topEnd = if (index == 0) OUTER else INNER,
    bottomStart = if (index == count - 1) OUTER else INNER,
    bottomEnd = if (index == count - 1) OUTER else INNER,
)

/** A group of rows. Each row gets its position-aware shape. */
@Composable
fun Group(rows: List<@Composable (Shape) -> Unit>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row -> row(groupShape(i, rows.size)) }
    }
}

/** Single card (a group of one). */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = GlypherColors.Card,
        shape = RoundedCornerShape(OUTER),
    ) { Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp), content = content) }
}

/**
 * Nothing-style press: no ripple. The surface sinks slightly, its fill lightens, and a light
 * haptic tick confirms the tap. Applies [shape] and [color] itself so the highlight follows them.
 */
@Composable
fun Modifier.press(
    shape: Shape,
    color: Color,
    pressedColor: Color = GlypherColors.CardPressed,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "press")
    val fill by animateColorAsState(if (pressed && enabled) pressedColor else color, tween(90), label = "fill")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .background(fill)
        .clickable(source, indication = null, enabled = enabled, role = role) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
}

@Composable
fun RowSurface(
    shape: Shape,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    minHeight: Dp = 76.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.press(shape, GlypherColors.Card, onClick = onClick) else Modifier.clip(shape).background(GlypherColors.Card))
            .heightIn(min = minHeight)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun RowTexts(title: String, subtitle: String?, modifier: Modifier = Modifier, titleColor: Color = GlypherColors.White) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = titleColor)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** "Always-on Glyph Toy  [switch]" row. */
@Composable
fun ToggleRow(shape: Shape, title: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    RowSurface(shape, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        RowTexts(title, subtitle, Modifier.weight(1f), if (enabled) GlypherColors.White else GlypherColors.Faint)
        Spacer(Modifier.width(16.dp))
        NothingSwitch(checked, onChange, enabled)
    }
}

/** Row that opens something; optional trailing text (e.g. "Done") instead of the chevron. */
@Composable
fun NavRow(shape: Shape, title: String, subtitle: String? = null, trailing: String? = null, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    RowSurface(shape, onClick = onClick) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(20.dp))
        }
        RowTexts(title, subtitle, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted)
        else ChevronIcon()
    }
}

/** Toy-picker style row: round preview, name and description, radio on the right. */
@Composable
fun RadioRow(shape: Shape, title: String, subtitle: String?, selected: Boolean, leading: @Composable () -> Unit, onClick: () -> Unit) {
    RowSurface(shape, onClick = onClick, minHeight = 112.dp, modifier = Modifier.semantics { contentDescription = title }) {
        leading()
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = GlypherColors.White, unselectedColor = GlypherColors.Muted),
        )
    }
}

/** A moment in a list: live preview, name, chosen look, on/off. Tapping opens its looks. */
@Composable
fun MomentRow(shape: Shape, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, leading: @Composable () -> Unit, onClick: () -> Unit) {
    RowSurface(shape, onClick = onClick, minHeight = 84.dp) {
        leading()
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        NothingSwitch(checked, onCheckedChange)
    }
}

// ---------------------------------------------------------------------------------------------
// Tiles: the 2-column cards on the Glyph app's main page.
// ---------------------------------------------------------------------------------------------

@Composable
fun Tile(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .press(RoundedCornerShape(OUTER), GlypherColors.Card, onClick = onClick)
            .heightIn(min = 168.dp)
            .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { icon() }
            if (checked != null && onCheckedChange != null) NothingSwitch(checked, onCheckedChange)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 18.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Lays out tiles two per row. */
@Composable
fun TileGrid(count: Int, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (0 until count).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { i -> tile(i, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Controls
// ---------------------------------------------------------------------------------------------

/** Nothing switch: white track with a black thumb when on; charcoal when off. */
@Composable
fun NothingSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val view = LocalView.current
    Switch(
        checked = checked,
        onCheckedChange = { on ->
            view.performHapticFeedback(if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
            onChange(on)
        },
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = GlypherColors.Black,
            checkedTrackColor = GlypherColors.White,
            checkedBorderColor = GlypherColors.White,
            uncheckedThumbColor = GlypherColors.Muted,
            uncheckedTrackColor = Color(0xFF2B2B2B),
            uncheckedBorderColor = Color(0xFF2B2B2B),
        ),
    )
}

/** Pill button. Primary is white on black text; secondary is a charcoal pill. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, primary: Boolean = false, selected: Boolean = primary, onClick: () -> Unit) {
    Box(
        modifier
            .press(CircleShape, if (selected) GlypherColors.White else GlypherColors.Card, if (selected) Color(0xFFDADADA) else GlypherColors.CardPressed, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = if (selected) GlypherColors.Black else GlypherColors.White)
    }
}

/** Red dot + label: the one place Glypher uses red, like Nothing's recording light. */
@Composable
fun LiveBadge(live: Boolean, text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .clip(CircleShape)
            .background(GlypherColors.Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (live) GlypherColors.Red else GlypherColors.Faint))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = if (live) GlypherColors.White else GlypherColors.Muted)
    }
}

// ---------------------------------------------------------------------------------------------
// Line icons, drawn rather than shipped, in the Glyph app's thin-stroke style.
// ---------------------------------------------------------------------------------------------

@Composable
fun IconTap(description: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).press(CircleShape, Color.Transparent, GlypherColors.Card, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { icon() }
}

@Composable
private fun LineIcon(size: Dp = 26.dp, color: Color = GlypherColors.White, draw: DrawScope.(stroke: Stroke) -> Unit) {
    Canvas(Modifier.size(size)) { draw(Stroke(width = this.size.width * 0.075f, cap = StrokeCap.Round)) }
}

@Composable
fun BackIcon() = LineIcon { s ->
    val w = size.width
    drawLine(GlypherColors.White, Offset(w * 0.15f, w * 0.5f), Offset(w * 0.85f, w * 0.5f), s.width, StrokeCap.Round)
    drawLine(GlypherColors.White, Offset(w * 0.15f, w * 0.5f), Offset(w * 0.45f, w * 0.2f), s.width, StrokeCap.Round)
    drawLine(GlypherColors.White, Offset(w * 0.15f, w * 0.5f), Offset(w * 0.45f, w * 0.8f), s.width, StrokeCap.Round)
}

@Composable
fun ChevronIcon(color: Color = GlypherColors.Muted) = LineIcon(20.dp) { s ->
    val w = size.width
    drawLine(color, Offset(w * 0.35f, w * 0.18f), Offset(w * 0.68f, w * 0.5f), s.width, StrokeCap.Round)
    drawLine(color, Offset(w * 0.68f, w * 0.5f), Offset(w * 0.35f, w * 0.82f), s.width, StrokeCap.Round)
}

@Composable
fun GearIcon() = LineIcon(28.dp) { s ->
    val c = Offset(size.width / 2, size.height / 2)
    val r = size.width * 0.3f
    drawCircle(GlypherColors.White, r, c, style = s)
    drawCircle(GlypherColors.White, size.width * 0.1f, c, style = s)
    for (k in 0 until 8) {
        val a = Math.PI * k / 4
        val from = Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat())
        val to = Offset(c.x + (r * 1.42f * kotlin.math.cos(a)).toFloat(), c.y + (r * 1.42f * kotlin.math.sin(a)).toFloat())
        drawLine(GlypherColors.White, from, to, s.width * 1.3f, StrokeCap.Round)
    }
}

@Composable
fun InfoIcon() = LineIcon(28.dp, GlypherColors.Muted) { s ->
    val c = Offset(size.width / 2, size.height / 2)
    drawCircle(GlypherColors.Muted, size.width * 0.42f, c, style = s)
    drawLine(GlypherColors.Muted, Offset(c.x, c.y - size.width * 0.02f), Offset(c.x, c.y + size.width * 0.2f), s.width, StrokeCap.Round)
    drawCircle(GlypherColors.Muted, s.width * 0.7f, Offset(c.x, c.y - size.width * 0.17f))
}

@Composable
fun ArrowIcon(up: Boolean, enabled: Boolean) = LineIcon(20.dp) { s ->
    val w = size.width
    val col = if (enabled) GlypherColors.White else GlypherColors.Faint
    val tipY = if (up) w * 0.25f else w * 0.75f
    val baseY = if (up) w * 0.6f else w * 0.4f
    drawLine(col, Offset(w * 0.2f, baseY), Offset(w * 0.5f, tipY), s.width, StrokeCap.Round)
    drawLine(col, Offset(w * 0.8f, baseY), Offset(w * 0.5f, tipY), s.width, StrokeCap.Round)
}
