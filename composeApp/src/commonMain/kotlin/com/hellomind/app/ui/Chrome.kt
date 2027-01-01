package com.hellomind.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.hellomind.app.state.EditorState
import kotlinx.coroutines.delay

/** Lets shared widgets (text fields, etc.) reach the editor state without threading it through every call. */
val LocalEditorState = staticCompositionLocalOf<EditorState?> { null }

object Brand {
    val Indigo = Color(0xFF5B4BE8)
    val IndigoDeep = Color(0xFF4338CA)
    val Violet = Color(0xFF8B5CF6)
    val Coral = Color(0xFFFF7A59)
    val Ink = Color(0xFF1E1B3A)
    val Muted = Color(0xFF6B6887)
    val Paper = Color(0xFFF6F5FC)
    val CardBorder = Color(0xFFE7E3F5)
    val Soft = Color(0xFFEFEDFB)
    val Teal = Color(0xFF14B8A6)
    val Amber = Color(0xFFF59E0B)
    val Ember = Color(0xFFF2422A)
    val Tangerine = Color(0xFFFF8A2B)
    val Peach = Color(0xFFFFD3B8)

    val DarkBg = Color(0xFF0E1120)
    val DarkSurface = Color(0xFF171B2E)
    val DarkSurface2 = Color(0xFF1F2440)
    val DarkBorder = Color(0xFF2A3152)
    val DarkText = Color(0xFFE8EAF6)
    val DarkMuted = Color(0xFF9AA3C7)
}

@Composable
fun HelloMindTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF818CF8), onPrimary = Color(0xFF0E1120),
            primaryContainer = Color(0xFF2B2F5C), onPrimaryContainer = Color(0xFFE0E7FF),
            secondary = Color(0xFFC4B5FD), tertiary = Brand.Coral,
            background = Brand.DarkBg, onBackground = Brand.DarkText,
            surface = Brand.DarkSurface, onSurface = Brand.DarkText,
            surfaceVariant = Brand.DarkSurface2, onSurfaceVariant = Brand.DarkMuted,
            outline = Brand.DarkBorder, outlineVariant = Brand.DarkBorder
        )
    } else {
        lightColorScheme(
            primary = Brand.Indigo, onPrimary = Color.White,
            primaryContainer = Brand.Soft, onPrimaryContainer = Brand.Ink,
            secondary = Brand.Violet, onSecondary = Color.White,
            tertiary = Brand.Coral,
            background = Brand.Paper, onBackground = Brand.Ink,
            surface = Color.White, onSurface = Brand.Ink,
            surfaceVariant = Color(0xFFF1EFFB), onSurfaceVariant = Brand.Muted,
            outline = Brand.CardBorder, outlineVariant = Color(0xFFEFEDF8)
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun LogoMark(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val corner = CornerRadius(0.235f * s, 0.235f * s)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFF9A4D), Color(0xFFFF5E2B), Color(0xFFE8371A)),
                start = Offset(0f, 0f), end = Offset(s, s)
            ),
            size = Size(s, s), cornerRadius = corner
        )
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.05f), Color.Transparent),
                center = Offset(0.24f * s, 0.12f * s), radius = 0.85f * s
            ),
            size = Size(s, s), cornerRadius = corner
        )
        val stroke = 0.082f * s
        val branchStroke = stroke * 0.72f
        val white = Color.White
        val round = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // H stem + crossbar on the left, M peaks on the right: one continuous "HM" ligature.
        drawPath(Path().apply {
            moveTo(0.31f * s, 0.36f * s)
            lineTo(0.31f * s, 0.74f * s)
        }, white, style = round)
        drawLine(white, Offset(0.31f * s, 0.58f * s), Offset(0.47f * s, 0.58f * s), stroke, StrokeCap.Round)
        drawPath(Path().apply {
            moveTo(0.47f * s, 0.74f * s)
            lineTo(0.47f * s, 0.37f * s)
            lineTo(0.585f * s, 0.57f * s)
            lineTo(0.70f * s, 0.37f * s)
            lineTo(0.70f * s, 0.74f * s)
        }, white, style = round)

        // Mind-map branch nodes on the outer terminals.
        drawLine(white, Offset(0.31f * s, 0.48f * s), Offset(0.21f * s, 0.48f * s), branchStroke, StrokeCap.Round)
        drawLine(white, Offset(0.70f * s, 0.60f * s), Offset(0.80f * s, 0.60f * s), branchStroke, StrokeCap.Round)
        drawLine(white, Offset(0.47f * s, 0.37f * s), Offset(0.40f * s, 0.28f * s), branchStroke, StrokeCap.Round)
        drawLine(white, Offset(0.70f * s, 0.37f * s), Offset(0.76f * s, 0.28f * s), branchStroke, StrokeCap.Round)
        val nodeRadius = 0.044f * s
        for ((x, y) in listOf(0.195f to 0.48f, 0.815f to 0.60f, 0.385f to 0.27f, 0.775f to 0.27f)) {
            drawCircle(white, nodeRadius, Offset(x * s, y * s))
        }
    }
}

@Composable
fun Wordmark(size: TextUnit = 20.sp, light: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Hello", fontSize = size, fontWeight = FontWeight.Bold,
            color = if (light) Color.White else Brand.Ember, letterSpacing = (-0.4).sp
        )
        Text(
            "Mind", fontSize = size, fontWeight = FontWeight.ExtraBold,
            color = if (light) Brand.Peach else Brand.Tangerine, letterSpacing = (-0.4).sp
        )
    }
}

/** Soft rounded card used across the app chrome. */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    background: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val base = modifier
        .clip(shape)
        .background(background)
        .border(1.dp, borderColor, shape)
        .let { if (onClick != null) it.clickable { onClick() } else it }
        .padding(padding)
    Column(modifier = base, content = content)
}

@Composable
fun ToolButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    accent: Color? = null,
    icon: String? = null,
    filled: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(9.dp)
    val baseAccent = accent ?: Brand.Indigo
    val bg = when {
        !enabled -> Color.Transparent
        filled -> if (hovered) baseAccent.copy(alpha = 0.88f) else baseAccent
        active -> MaterialTheme.colorScheme.primaryContainer
        hovered -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
        filled -> Color.White
        accent != null -> accent
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        hovered -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
    }
    val borderMod = when {
        !enabled || filled -> Modifier
        hovered || active -> Modifier.border(
            1.dp,
            (if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.32f) else baseAccent.copy(alpha = 0.5f)),
            shape
        )
        else -> Modifier
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(borderMod)
            .hoverable(interaction, enabled = enabled)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!icon.isNullOrEmpty()) {
                Text(icon, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                HSpace(5.dp)
            }
            Text(label, color = fg, fontSize = 13.sp, fontWeight = if (filled || active || hovered) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier.padding(top = 12.dp, bottom = 6.dp),
        fontSize = 11.sp, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.2.sp
    )
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun HSpace(w: Dp) { Spacer(Modifier.width(w)) }

@Composable
fun VSpace(h: Dp) { Spacer(Modifier.height(h)) }


private class TipPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4)
        val x = (anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2).coerceIn(4, maxX)
        var y = anchorBounds.bottom + 6
        if (y + popupContentSize.height > windowSize.height - 4) {
            y = anchorBounds.top - popupContentSize.height - 6
        }
        return IntOffset(x, y.coerceAtLeast(4))
    }
}

/**
 * Lightweight hover tooltip (desktop). Wraps any control; shows [text] in a small dark bubble
 * just below the hovered element, nudging above it when there is no room at the bottom.
 */
@Composable
fun HoverTip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(modifier.hoverable(interaction)) {
        content()
        if (hovered && text.isNotEmpty()) {
            Popup(
                popupPositionProvider = remember { TipPositionProvider() },
                properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false)
            ) {
                val shape = RoundedCornerShape(9.dp)
                Box(
                    Modifier
                        .shadow(8.dp, shape, clip = false)
                        .clip(shape)
                        .background(Brand.Ink.copy(alpha = 0.96f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                }
            }
        }
    }
}

/**
 * Compact text field with soft border, used in the inspector, top bar and dialogs.
 * Reports focus to [EditorState] so global shortcuts don't steal keys while typing, and
 * invokes [onFocusLost] so callers can end an undo-coalescing session.
 *
 * Extras for the search box and dialogs: [requestFocusOnAppear] / [selectAllOnFocus] /
 * [focusToken] (bump to refocus + select all), [onShiftEnter], [onEscape], and a [trailing]
 * overlay (e.g. match counter + clear button) whose width is reserved via [trailingWidth].
 */
@Composable
fun SoftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minHeight: Dp = 40.dp,
    fontSize: TextUnit = 13.sp,
    onEnter: (() -> Unit)? = null,
    onFocusLost: (() -> Unit)? = null,
    onShiftEnter: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
    requestFocusOnAppear: Boolean = false,
    selectAllOnFocus: Boolean = false,
    focusToken: Int = 0,
    trailing: (@Composable () -> Unit)? = null,
    trailingWidth: Dp = 0.dp
) {
    val shape = RoundedCornerShape(10.dp)
    val tracker = LocalEditorState.current
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    var tfv by remember {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    // Keep the local selection-bearing value in sync when the owner changes the text.
    if (tfv.text != value) {
        tfv = TextFieldValue(value, TextRange(value.length))
    }
    // If the field is removed while focused (switching screens, closing a panel, picking another
    // topic), release its focus slot so global shortcuts are not disabled forever.
    DisposableEffect(tracker) {
        onDispose {
            if (focused) tracker?.onInputFocus(false)
        }
    }
    var handledFocusToken by remember { mutableStateOf(focusToken) }
    // Only react to a token bump that happens while this field is alive. A freshly composed field
    // (window resized across the compact breakpoint, panel re-shown, …) must not steal focus just
    // because Ctrl+F was used earlier in the session.
    LaunchedEffect(requestFocusOnAppear, focusToken) {
        val tokenAdvanced = focusToken != handledFocusToken
        if (tokenAdvanced) handledFocusToken = focusToken
        if (requestFocusOnAppear || tokenAdvanced) {
            delay(40)
            runCatching { focusRequester.requestFocus() }
            if (selectAllOnFocus || tokenAdvanced) {
                tfv = tfv.copy(selection = TextRange(0, tfv.text.length))
            }
        }
    }
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f), shape)
            .heightIn(min = minHeight),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(
                placeholder,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp + trailingWidth),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontSize = fontSize,
                maxLines = 1
            )
        }
        BasicTextField(
            value = tfv,
            onValueChange = { nv ->
                tfv = nv
                if (nv.text != value) onValueChange(nv.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp + trailingWidth, top = 9.dp, bottom = 9.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { st ->
                    if (st.isFocused != focused) {
                        focused = st.isFocused
                        tracker?.onInputFocus(st.isFocused)
                        if (st.isFocused && selectAllOnFocus) {
                            tfv = tfv.copy(selection = TextRange(0, tfv.text.length))
                        }
                        if (!st.isFocused) onFocusLost?.invoke()
                    }
                }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when {
                        e.key == Key.Enter && e.isShiftPressed && onShiftEnter != null -> {
                            onShiftEnter(); true
                        }
                        e.key == Key.Enter && onEnter != null -> {
                            onEnter(); true
                        }
                        e.key == Key.Escape && onEscape != null -> {
                            onEscape(); true
                        }
                        else -> false
                    }
                },
            singleLine = singleLine,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = fontSize),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
        )
        if (trailing != null) {
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
                contentAlignment = Alignment.Center
            ) { trailing() }
        }
    }
}

@Composable
fun SelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color? = null
) {
    val shape = RoundedCornerShape(10.dp)
    val base = accent ?: Brand.Indigo
    val bg = if (selected) base.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val border = if (selected) base else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val fg = if (selected) base else MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, border, shape)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}