package com.hellomind.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.layout.drawMindMap
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.MarkerPalette
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Topic
import com.hellomind.app.model.findById
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.filterVisible
import com.hellomind.app.render.DrawOptions
import com.hellomind.app.state.EditorState
import kotlin.math.floor

@Composable
fun MindMapCanvas(state: EditorState, modifier: Modifier = Modifier) {
    val sheet = state.sheet
    val theme = state.theme
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val layout = remember(sheet, theme.id) { MapLayoutEngine.layout(sheet) }
    val drawOptions = remember(theme) { DrawOptions(theme = theme) }

    val card = MaterialTheme.colorScheme.surface
    val bg = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var laidOutOnce by remember { mutableStateOf(false) }
    var dragMoved by remember { mutableStateOf(false) }

    fun clampZoom(z: Float): Float = z.coerceIn(0.15f, 4f)

    fun fit(sz: IntSize) {
        if (layout.bounds.width <= 0f || layout.bounds.height <= 0f || sz.width <= 0 || sz.height <= 0) return
        val pad = with(density) { 44.dp.toPx() }
        val availW = (sz.width - pad * 2).coerceAtLeast(1f)
        val availH = (sz.height - pad * 2).coerceAtLeast(1f)
        val z = minOf(availW / layout.bounds.width, availH / layout.bounds.height).coerceIn(0.15f, 1f)
        zoom = z
        pan = Offset(
            (sz.width - layout.bounds.width * z) / 2f - layout.bounds.left * z,
            (sz.height - layout.bounds.height * z) / 2f - layout.bounds.top * z
        )
    }

    fun zoomBy(factor: Float, around: Offset) {
        val old = zoom
        val next = clampZoom(old * factor)
        if (next == old) return
        pan = Offset(
            around.x - (around.x - pan.x) * (next / old),
            around.y - (around.y - pan.y) * (next / old)
        )
        zoom = next
    }

    fun zoomTo100() {
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) { zoom = 1f; return }
        val c = Offset(sz.width / 2f, sz.height / 2f)
        zoomBy(clampZoom(1f) / zoom, c)
    }

    fun focusOn(id: String) {
        val n = layout.node(id) ?: return
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) return
        val target = Offset(sz.width / 2f, sz.height / 2f)
        pan = Offset(target.x - n.x * zoom, target.y - n.y * zoom)
    }

    LaunchedEffect(state.fitToken) {
        val sz = canvasSize
        if (sz.width > 0 && sz.height > 0) fit(sz)
    }
    LaunchedEffect(state.focusToken) {
        state.focusId?.let { focusOn(it) }
    }
    LaunchedEffect(sheet.id, sheet.structure) {
        laidOutOnce = false
    }

    // Expose zoom/pan to other UI through derived values stored in a holder would be overkill;
    // we keep the zoom readout in state via a simple mutable callback list.
    val zoomState = remember { mutableStateOf(1f) }
    zoomState.value = zoom
    ZoomBus.current = zoomState

    Box(modifier.fillMaxSize().clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wPx = constraints.maxWidth.toFloat()
            val hPx = constraints.maxHeight.toFloat()
            Box(
                Modifier.fillMaxSize().onSizeChanged { sz ->
                    canvasSize = sz
                    if (!laidOutOnce && sz.width > 0 && sz.height > 0) {
                        laidOutOnce = true
                        fit(sz)
                    }
                }
            ) {
                Canvas(
                    Modifier.fillMaxSize().pointerInput(layout, sheet.id) {
                        detectTapGestures(
                            onTap = { pos ->
                                val world = (pos - pan) / zoom
                                val t = layout.hitTest(world)
                                if (state.editingId != null) state.commitEdit()
                                state.select(t?.id)
                            },
                            onDoubleTap = { pos ->
                                val world = (pos - pan) / zoom
                                val t = layout.hitTest(world)
                                if (t != null) {
                                    state.select(t.id)
                                    state.startEdit(t.id)
                                }
                            }
                        )
                    }.pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragMoved = false },
                            onDrag = { change, amount ->
                                change.consume()
                                if (amount.getDistance() > 0.5f) dragMoved = true
                                pan += amount
                            }
                        )
                    }.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val scrollDelta = event.changes.sumOf { it.scrollDelta.y.toDouble() }.toFloat()
                                if (scrollDelta != 0f) {
                                    val pos = event.changes.first().position
                                    // Exponential while keeping trackpad-friendly small steps.
                                    val factor = 1.14f.pow(-scrollDelta.coerceIn(-6f, 6f))
                                    zoomBy(factor, pos)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                ) {
                    drawRect(bg)
                    withTransform({
                        translate(pan.x, pan.y)
                        scale(zoom, zoom, pivot = Offset.Zero)
                    }) {
                        val viewLeft = -pan.x / zoom
                        val viewTop = -pan.y / zoom
                        val viewW = size.width / zoom
                        val viewH = size.height / zoom
                        val visible = Rect(viewLeft - 120f, viewTop - 120f, viewLeft + viewW + 120f, viewTop + viewH + 120f)
                        drawMindMap(
                            layout = layout,
                            sheet = sheet,
                            style = drawOptions,
                            measurer = measurer,
                            density = Density(density.density, 1f),
                            options = DrawOptions(theme = theme, viewport = visible)
                        )
                    }
                }

                // Inline title editor for the selected topic
                val editing = state.editingId
                if (editing != null) {
                    val node = layout.node(editing)
                    val topic = sheet.root.findById(editing)
                    if (node != null && topic != null) {
                        val screenX = node.x * zoom + pan.x
                        val screenY = node.y * zoom + pan.y
                        val wDp = (node.w * zoom).toDp()
                        val hDp = (node.h * zoom).toDp()
                        val xDp = screenX.toDp() - wDp / 2f
                        val yDp = screenY.toDp() - hDp / 2f
                        TopicEditor(
                            topic = topic,
                            sheet = sheet,
                            theme = theme,
                            width = wDp,
                            height = hDp,
                            modifier = Modifier.align(Alignment.TopStart).offset(xDp, yDp),
                            onDone = { text -> state.commitEdit(text) },
                            onCancel = { state.cancelEdit() }
                        )
                    }
                }
            }
        }

        // Zoom & pan controls
        Row(
            Modifier.align(Alignment.BottomEnd).padding(14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(card.copy(alpha = 0.94f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZoomButton("−", ink) { zoomBy(0.86f, centerPoint(canvasSize)) }
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { zoomTo100() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "%.0f%%".format(zoom * 100f), fontSize = 12.sp, color = ink,
                    fontWeight = FontWeight.Medium, maxLines = 1
                )
            }
            ZoomButton("＋", ink) { zoomBy(1.16f, centerPoint(canvasSize)) }
            Box(Modifier.padding(horizontal = 6.dp).widthIn(min = 1.dp) { androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 0.5.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)).fillMaxSize()) })
            ZoomButton("适应画布", ink) { fit(canvasSize) }
        }
    }
}

private fun centerPoint(sz: IntSize): Offset = Offset(sz.width / 2f, sz.height / 2f)

/** Tiny holder so the top bar could show zoom if needed later. */
object ZoomBus {
    var current: androidx.compose.runtime.MutableState<Float>? = null
}

@Composable
private fun ZoomButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, color = color, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun TopicEditor(
    topic: Topic,
    sheet: Sheet,
    theme: com.hellomind.app.model.MindTheme,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onDone: (String) -> Unit,
    onCancel: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val d = topic.depth
    val nodeStyle = theme.styleFor(d, sheet.structure)
    val isTable = sheet.structure == StructureType.TREE_TABLE
    val fg = parseHexOrNull(topic.style?.textColor) ?: nodeStyle.textColor
    val bg = parseHexOrNull(topic.style?.fill) ?: nodeStyle.fill
    val editBg = if (bg.alpha < 0.99f) theme.canvasBg else bg
    val stroke = if (d == 0) theme.branchColors[0] else theme.branchColors[lineColorIndex(topic, theme)]
    val baseSize = topic.style?.fontSize?.sp ?: nodeStyle.fontSize.sp
    val scaled = with(density) { (width / 4f).toSp() }
    val fontSize = minOf(baseSize, maxOf(scaled, 10.sp))
    val weight = when {
        topic.style?.bold == true -> FontWeight.Bold
        topic.style?.bold == false -> FontWeight.Normal
        else -> nodeStyle.weight
    }
    val shape = RoundedCornerShape(nodeStyle.corner)

    Box(
        modifier
            .clip(shape)
            .background(editBg)
            .border(nodeStyle.borderWidth + 1.2.dp, stroke, shape),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = state_editingValue,
            onValueChange = {},
            textStyle = TextStyle(),
            modifier = Modifier.fillMaxSize()
        )
    }
}
