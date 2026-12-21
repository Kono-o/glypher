package dev.glypher.app.ui

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.theme.GlypherColors

// ---------------------------------------------------------------------------------------------
// Persistent title and actions with an optional preview above the scrolling controls.
// Mirrors Nothing's Glyph app and toy picker screens.
// ---------------------------------------------------------------------------------------------

@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    pinned: (@Composable () -> Unit)? = null,
    /** Which tab is showing: each one scrolls on its own and opens at the top. */
    section: Any? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(GlypherColors.Black)) {
        PageHeader(title, onBack, actions)
        BoxWithConstraints(Modifier.weight(1f)) {
            // Decided by the tallest the page has been, not the room left over: the keyboard coming
            // up must not move a search field into the list, which would drop focus and close it.
            var tallest by remember { mutableStateOf(0.dp) }
            if (maxHeight > tallest) tallest = maxHeight
            val pin = tallest >= 540.dp
            Column {
                if (pin) pinned?.invoke()
                key(section) {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 36.dp)) {
                        if (!pin && pinned != null) item("compact-preview") { pinned() }
                        content()
                    }
                }
            }
        }
    }
}

@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) 22.dp else 4.dp, end = 16.dp)
            .heightIn(min = if (onBack == null) 86.dp else 68.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconTap("Back", onBack) { BackIcon() }
        Text(
            title, Modifier.weight(1f).padding(end = 8.dp),
            style = if (onBack == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
            color = GlypherColors.White,
        )
        actions()
    }
}

/** Small grey header above a group: "System", "Tools", "Triggers". */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) = SectionTitle(text, modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 10.dp))

/** The words of a [SectionHeader] alone, for a row that has more in it. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier, style = DotStyle.copy(fontSize = 16.sp, letterSpacing = 0.5.sp), color = GlypherColors.White, maxLines = 1)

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

internal val LocalPillFill = compositionLocalOf { GlypherColors.Card }

/** Single card (a group of one). */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = GlypherColors.Card,
        shape = RoundedCornerShape(OUTER),
    ) {
        // Pills are card-coloured on the black page, so on a card they need the next step up.
        CompositionLocalProvider(LocalPillFill provides GlypherColors.Outline) { Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp), content = content) }
    }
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
    onLongClick: (() -> Unit)? = null,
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
        .then(
            if (onLongClick == null) Modifier.clickable(source, indication = null, enabled = enabled, role = role) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            } else Modifier.longPressable(source, enabled, role, onLongClick) {
                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                onClick()
            },
        )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.longPressable(source: MutableInteractionSource, enabled: Boolean, role: Role, onLongClick: () -> Unit, onClick: () -> Unit) =
    combinedClickable(source, indication = null, enabled = enabled, role = role, onLongClick = onLongClick, onClick = onClick)

@Composable
fun RowSurface(
    shape: Shape,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    minHeight: Dp = 76.dp,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.press(shape, GlypherColors.Card, onLongClick = onLongClick, onClick = onClick) else Modifier.clip(shape).background(GlypherColors.Card))
            .heightIn(min = minHeight)
            .padding(horizontal = 18.dp, vertical = 12.dp),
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
fun RadioRow(shape: Shape, title: String, subtitle: String?, selected: Boolean, leading: @Composable () -> Unit, onDelete: (() -> Unit)? = null, multi: Boolean = false, onClick: () -> Unit) {
    RowSurface(shape, onClick = onClick, minHeight = 90.dp, modifier = Modifier.semantics { contentDescription = title }) {
        leading()
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = GlypherColors.White)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        if (onDelete != null) IconTap("Delete $title", onDelete) { TrashIcon() }
        if (multi) androidx.compose.material3.Checkbox(
            selected, { onClick() },
            colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = GlypherColors.White, checkmarkColor = GlypherColors.Black, uncheckedColor = GlypherColors.Muted),
        ) else RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = GlypherColors.White, unselectedColor = GlypherColors.Muted),
        )
    }
}

/** An event in a list: live preview, name, chosen glyph, on/off. Tapping opens its glyphs. */
@Composable
fun EventRow(shape: Shape, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, leading: @Composable () -> Unit, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val ink by animateColorAsState(if (checked) GlypherColors.White else GlypherColors.Faint, tween(200), label = "ink")
    RowSurface(shape, onClick = onClick, minHeight = 80.dp, onLongClick = onLongClick) {
        leading()
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = if (checked) GlypherColors.Muted else GlypherColors.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        NothingSwitch(checked, onCheckedChange)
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
fun Pill(text: String, modifier: Modifier = Modifier, primary: Boolean = false, selected: Boolean = primary, fill: Color = LocalPillFill.current, onClick: () -> Unit) {
    Box(
        modifier
            .press(CircleShape, if (selected) GlypherColors.White else fill, if (selected) Color(0xFFDADADA) else GlypherColors.CardPressed, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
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
fun TrashIcon(color: Color = GlypherColors.Muted) = LineIcon(20.dp) { s ->
    val w = size.width
    fun seg(x: Float, y: Float, a: Float, b: Float) = drawLine(color, Offset(w * x, w * y), Offset(w * a, w * b), s.width, StrokeCap.Round)
    seg(0.14f, 0.25f, 0.86f, 0.25f); seg(0.4f, 0.1f, 0.6f, 0.1f)
    seg(0.24f, 0.25f, 0.3f, 0.9f); seg(0.76f, 0.25f, 0.7f, 0.9f); seg(0.3f, 0.9f, 0.7f, 0.9f)
    seg(0.42f, 0.42f, 0.43f, 0.72f); seg(0.58f, 0.42f, 0.57f, 0.72f)
}

/** Six dots: hold and drag. */
@Composable
fun PlayIcon(stop: Boolean, color: Color = GlypherColors.White) = Canvas(Modifier.size(16.dp)) {
    if (stop) drawRoundRect(color, Offset(size.width * .12f, size.height * .12f), size * .76f, androidx.compose.ui.geometry.CornerRadius(size.width * .16f))
    else drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width * .2f, size.height * .06f); lineTo(size.width * .94f, size.height * .5f); lineTo(size.width * .2f, size.height * .94f); close() }, color)
}

@Composable
fun ExportIcon(color: Color = GlypherColors.Muted) = LineIcon(20.dp) { s ->
    val w = size.width
    fun line(x: Float, y: Float, a: Float, b: Float) = drawLine(color, Offset(x * w, y * w), Offset(a * w, b * w), s.width, StrokeCap.Round)
    line(.5f, .08f, .5f, .62f); line(.5f, .08f, .28f, .3f); line(.5f, .08f, .72f, .3f)
    line(.12f, .58f, .12f, .9f); line(.12f, .9f, .88f, .9f); line(.88f, .9f, .88f, .58f)
}

@Composable
fun GripIcon(color: Color = GlypherColors.Muted) = LineIcon(22.dp) { s ->
    for (x in listOf(0.36f, 0.64f)) for (y in listOf(0.22f, 0.5f, 0.78f)) drawCircle(color, s.width * 0.9f, Offset(size.width * x, size.width * y))
}

@Composable
fun ChevronIcon(color: Color = GlypherColors.Muted) = LineIcon(20.dp) { s ->
    val w = size.width
    drawLine(color, Offset(w * 0.35f, w * 0.18f), Offset(w * 0.68f, w * 0.5f), s.width, StrokeCap.Round)
    drawLine(color, Offset(w * 0.68f, w * 0.5f), Offset(w * 0.35f, w * 0.82f), s.width, StrokeCap.Round)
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

/** A curved arrow back or forward. */
@Composable
fun UndoIcon(enabled: Boolean, back: Boolean) = LineIcon(22.dp) { s ->
    val w = size.width
    val col = if (enabled) GlypherColors.White else Color(0xFF4A4A4A)
    fun x(v: Float) = if (back) w * v else w * (1 - v)
    drawLine(col, Offset(x(0.12f), w * 0.36f), Offset(x(0.62f), w * 0.36f), s.width, StrokeCap.Round)
    drawLine(col, Offset(x(0.12f), w * 0.36f), Offset(x(0.34f), w * 0.15f), s.width, StrokeCap.Round)
    drawLine(col, Offset(x(0.12f), w * 0.36f), Offset(x(0.34f), w * 0.57f), s.width, StrokeCap.Round)
    val box = androidx.compose.ui.geometry.Rect(Offset(x(0.62f), w * 0.6f), w * 0.24f)
    drawArc(col, -90f, if (back) 180f else -180f, false, box.topLeft, box.size, style = s)
    drawLine(col, Offset(x(0.62f), w * 0.84f), Offset(x(0.36f), w * 0.84f), s.width, StrokeCap.Round)
}

@Composable
fun SearchIcon(color: Color = GlypherColors.White) = LineIcon(22.dp) { s ->
    val w = size.width
    drawCircle(color, w * 0.3f, Offset(w * 0.42f, w * 0.42f), style = s)
    drawLine(color, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.9f, w * 0.9f), s.width, StrokeCap.Round)
}

@Composable
fun EyeIcon(open: Boolean) = LineIcon(22.dp) { s ->
    val w = size.width
    val col = if (open) GlypherColors.White else GlypherColors.Faint
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.06f, w * 0.5f)
        quadraticTo(w * 0.5f, w * 0.05f, w * 0.94f, w * 0.5f)
        quadraticTo(w * 0.5f, w * 0.95f, w * 0.06f, w * 0.5f)
    }
    drawPath(path, col, style = s)
    drawCircle(col, w * 0.13f)
    if (!open) drawLine(col, Offset(w * 0.15f, w * 0.88f), Offset(w * 0.85f, w * 0.12f), s.width, StrokeCap.Round)
}
