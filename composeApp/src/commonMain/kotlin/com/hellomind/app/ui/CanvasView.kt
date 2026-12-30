package com.hellomind.app.ui

import com.hellomind.app.i18n.L

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed as pointerShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapNode
import com.hellomind.app.layout.RectF
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Topic
import com.hellomind.app.model.findById
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.indexOfChild
import com.hellomind.app.model.toColor
import com.hellomind.app.platform.nowMillis
import com.hellomind.app.platform.platformName
import com.hellomind.app.render.DrawOptions
import com.hellomind.app.render.Renderer
import com.hellomind.app.render.drawMindMap
import com.hellomind.app.state.EditorState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class ViewportState {
    var scale by mutableStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
}

private data class ViewportSnapshot(val scale: Float, val offset: Offset)
private data class MiniTransform(val k: Float, val ox: Float, val oy: Float)

private fun miniTransform(w: Float, h: Float, b: RectF): MiniTransform {
    if (w <= 0f || h <= 0f || b.w <= 0f || b.h <= 0f) return MiniTransform(0f, 0f, 0f)
    val k = min(w / b.w, h / b.h)
    return MiniTransform(k, (w - b.w * k) / 2f - b.x * k, (h - b.h * k) / 2f - b.y * k)
}

private const val IDLE_AFTER_MILLIS = 2200L
private const val MIN_ZOOM = 0.12f
private const val MAX_ZOOM = 4f

@Composable
fun MindMapCanvas(
    layout: MapLayout,
    theme: MindTheme,
    state: EditorState,
    searchMatches: Set<String>,
    modifier: Modifier = Modifier
) {
    val vp = remember { ViewportState() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val layoutState = rememberUpdatedState(layout)
    val themeState = rememberUpdatedState(theme)
    var initialFitDone by remember { mutableStateOf(false) }
    var zoomMenuOpen by remember { mutableStateOf(false) }

    val activity = remember { longArrayOf(nowMillis()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var menuPos by remember { mutableStateOf(Offset.Zero) }
    var boxStart by remember { mutableStateOf<Offset?>(null) }
    var boxEnd by remember { mutableStateOf<Offset?>(null) }

    // Viewport history for mouse side buttons / Alt+Left/Right.
    val backStack = remember { mutableStateListOf<ViewportSnapshot>() }
    val forwardStack = remember { mutableStateListOf<ViewportSnapshot>() }
    val lastHistoryAt = remember { longArrayOf(0L) }

    fun viewportSnapshot() = ViewportSnapshot(vp.scale, vp.offset)

    fun recordViewport(force: Boolean = true) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val now = nowMillis()
        if (!force && now - lastHistoryAt[0] < 420L) return
        val cur = viewportSnapshot()
        if (backStack.lastOrNull() == cur) {
            lastHistoryAt[0] = now
            return
        }
        backStack.add(cur)
        if (backStack.size > 60) backStack.removeAt(0)
        forwardStack.clear()
        lastHistoryAt[0] = now
    }

    fun historyBack() {
        if (backStack.isEmpty()) return
        forwardStack.add(viewportSnapshot())
        val s = backStack.removeAt(backStack.lastIndex)
        vp.scale = s.scale
        vp.offset = s.offset
        lastHistoryAt[0] = nowMillis()
    }

    fun historyForward() {
        if (forwardStack.isEmpty()) return
        backStack.add(viewportSnapshot())
        val s = forwardStack.removeAt(forwardStack.lastIndex)
        vp.scale = s.scale
        vp.offset = s.offset
        lastHistoryAt[0] = nowMillis()
    }

    DisposableEffect(Unit) {
        onDispose { state.canvasIdle = false }
    }

    // Always pass/read `canvasSize` directly (never a rememberUpdatedState snapshot): fit() is
    // also called from onSizeChanged, where the snapshot would still hold the previous size.
    fun fit(sz: IntSize = canvasSize, record: Boolean = true) {
        if (sz.width <= 0 || sz.height <= 0) return
        val b = layoutState.value.bounds
        if (b.w <= 0f || b.h <= 0f) return
        if (record) recordViewport()
        val sc = (min(sz.width / b.w, sz.height / b.h) * 0.94f).coerceIn(MIN_ZOOM, 1.05f)
        vp.scale = sc
        vp.offset = Offset((sz.width - b.w * sc) / 2f - b.x * sc, (sz.height - b.h * sc) / 2f - b.y * sc)
    }

    fun fitRect(b: RectF, maxScale: Float = 1.8f, sz: IntSize = canvasSize, record: Boolean = true) {
        if (sz.width <= 0 || sz.height <= 0 || b.w <= 0f || b.h <= 0f) return
        if (record) recordViewport()
        val sc = (min(sz.width / b.w, sz.height / b.h) * 0.94f).coerceIn(MIN_ZOOM, maxScale)
        vp.scale = sc
        vp.offset = Offset((sz.width - b.w * sc) / 2f - b.x * sc, (sz.height - b.h * sc) / 2f - b.y * sc)
    }

    fun subtreeBounds(id: String): RectF? {
        val root = state.sheet.root.findById(id) ?: return null
        var out: RectF? = null
        fun visit(t: Topic) {
            layoutState.value.node(t.id)?.let { n ->
                val r = RectF(n.x, n.y, n.w, n.h)
                out = out?.union(r) ?: r
            }
            if (!t.collapsed) t.children.forEach(::visit)
        }
        visit(root)
        return out?.inflate(48f)
    }

    fun zoomBy(factor: Float, pivot: Offset, record: Boolean = false) {
        if (record) recordViewport()
        val old = vp.scale
        val ns = (old * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val k = ns / old
        vp.offset = pivot - (pivot - vp.offset) * k
        vp.scale = ns
    }

    fun zoomToScale(target: Float, pivot: Offset, record: Boolean = true) {
        if (record) recordViewport()
        val old = vp.scale
        val ns = target.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val k = ns / old
        vp.offset = pivot - (pivot - vp.offset) * k
        vp.scale = ns
    }

    fun zoomTo100(sz: IntSize = canvasSize, record: Boolean = true) {
        if (sz.width <= 0 || sz.height <= 0) return
        val b = layoutState.value.bounds
        if (record) recordViewport()
        vp.scale = 1f
        vp.offset = Offset(sz.width / 2f - b.cx, sz.height / 2f - b.cy)
    }

    fun applyBoxZoom(start: Offset, end: Offset) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0 || vp.scale <= 0f) return
        val x0 = min(start.x, end.x)
        val y0 = min(start.y, end.y)
        val rw = abs(end.x - start.x)
        val rh = abs(end.y - start.y)
        if (rw < 24f || rh < 24f) return
        val wx = (x0 - vp.offset.x) / vp.scale
        val wy = (y0 - vp.offset.y) / vp.scale
        val ww = rw / vp.scale
        val wh = rh / vp.scale
        if (ww <= 0f || wh <= 0f) return
        recordViewport()
        val ns = min(canvasSize.width / ww, canvasSize.height / wh).coerceIn(MIN_ZOOM, MAX_ZOOM)
        vp.scale = ns
        vp.offset = Offset(
            canvasSize.width / 2f - (wx + ww / 2f) * ns,
            canvasSize.height / 2f - (wy + wh / 2f) * ns
        )
    }

    suspend fun panTo(target: Offset) {
        val start = vp.offset
        if ((target - start).getDistanceSquared() < 1f) {
            vp.offset = target
            return
        }
        val t = Animatable(0f)
        t.animateTo(1f, animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)) {
            vp.offset = Offset(
                start.x + (target.x - start.x) * value,
                start.y + (target.y - start.y) * value
            )
        }
        vp.offset = target
    }

    // Only explicit "fit" requests re-fit the viewport — window resizes / the soft keyboard
    // must not move the canvas out from under the user.
    LaunchedEffect(state.fitToken) {
        if (state.fitToken > 0) fit(record = true)
    }

    LaunchedEffect(state.fitSelectedToken) {
        if (state.fitSelectedToken <= 0) return@LaunchedEffect
        val id = state.selectedId ?: return@LaunchedEffect
        val b = subtreeBounds(id) ?: return@LaunchedEffect
        fitRect(b, maxScale = 1.8f, record = true)
    }

    // Search jump / outline focus: glide to the node, and don't zoom out below a readable 80%.
    LaunchedEffect(state.focusToken) {
        if (state.focusToken <= 0) return@LaunchedEffect
        val id = state.focusId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) return@LaunchedEffect
        recordViewport()
        val ns = vp.scale.coerceAtLeast(0.8f)
        vp.scale = ns
        panTo(Offset(sz.width / 2f - (n.x + n.w / 2f) * ns, sz.height / 2f - (n.y + n.h / 2f) * ns))
    }

    // F: centre the selected node, zooming in to at least 100% for reading/editing.
    LaunchedEffect(state.focusSelectedToken) {
        if (state.focusSelectedToken == 0) return@LaunchedEffect
        val id = state.selectedId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) return@LaunchedEffect
        recordViewport()
        val ns = vp.scale.coerceAtLeast(1f)
        vp.scale = ns
        panTo(Offset(sz.width / 2f - (n.x + n.w / 2f) * ns, sz.height / 2f - (n.y + n.h / 2f) * ns))
    }

    LaunchedEffect(state.zoomInToken) {
        if (state.zoomInToken > 0 && canvasSize.width > 0 && canvasSize.height > 0) {
            zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f), record = true)
        }
    }
    LaunchedEffect(state.zoomOutToken) {
        if (state.zoomOutToken > 0 && canvasSize.width > 0 && canvasSize.height > 0) {
            zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f), record = true)
        }
    }
    LaunchedEffect(state.zoomResetToken) {
        if (state.zoomResetToken > 0) zoomTo100(record = true)
    }

    LaunchedEffect(state.viewportBackToken) {
        if (state.viewportBackToken > 0) historyBack()
    }
    LaunchedEffect(state.viewportForwardToken) {
        if (state.viewportForwardToken > 0) historyForward()
    }

    // Floating controls fade to a quiet ghost after a pause in pointer activity.
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            val idleNow = nowMillis() - activity[0] > IDLE_AFTER_MILLIS
            if (state.canvasIdle != idleNow) state.canvasIdle = idleNow
        }
    }

    val editNode = state.editingId?.let { layout.node(it) }

    // Whether the map has been panned completely out of sight.
    val mapOutOfView = canvasSize.width > 0 && canvasSize.height > 0 && run {
        val s = vp.scale
        val visible = RectF(-vp.offset.x / s, -vp.offset.y / s, canvasSize.width / s, canvasSize.height / s)
        !visible.intersects(layout.bounds)
    }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { sz ->
                val old = canvasSize
                canvasSize = sz
                // First time the canvas gets a real size: frame the whole map.
                if (!initialFitDone && sz.width > 0 && sz.height > 0) {
                    initialFitDone = true
                    fit(sz, record = false)
                } else if (initialFitDone && old.width > 0 && sz.width != old.width) {
                    // Side panels slide in/out: compensate half of the width delta so the canvas
                    // centre stays where the user was looking instead of jumping sideways.
                    vp.offset = Offset(vp.offset.x + (sz.width - old.width) / 2f, vp.offset.y)
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        if (state.editingId != null) state.commitEdit()
                        menuFor = null
                        val w = (pos - vp.offset) / vp.scale
                        val hit = layoutState.value.hitTest(w.x, w.y)
                        if (hit != null) state.select(hit.id) else state.select(null)
                    },
                    onDoubleTap = { pos ->
                        val w = (pos - vp.offset) / vp.scale
                        val hit = layoutState.value.hitTest(w.x, w.y)
                        if (hit != null) {
                            state.startEdit(hit.id)
                        } else {
                            // Double-clicking empty canvas ends any edit and clears the selection.
                            if (state.editingId != null) state.commitEdit()
                            state.select(null)
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                // Left/middle drag pans; touchpad/touch screens also report pinch zoom here.
                detectTransformGestures { centroid, pan, zoom, _ ->
                    // Right-button box selection owns the pointer stream; never pan/zoom at the same time.
                    if (boxStart != null) return@detectTransformGestures
                    if (zoom != 1f || pan != Offset.Zero) recordViewport(force = false)
                    val old = vp.scale
                    val ns = (old * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    val k = ns / old
                    vp.offset = centroid - (centroid - vp.offset) * k + pan
                    vp.scale = ns
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type == PointerEventType.Scroll) {
                            val ch = e.changes.firstOrNull() ?: continue
                            val mods = e.keyboardModifiers
                            val sy = ch.scrollDelta.y
                            val sx = ch.scrollDelta.x
                            if (mods.pointerShiftPressed) {
                                // Shift + wheel pans horizontally by one notch per tick.
                                if (sy != 0f) {
                                    recordViewport(force = false)
                                    vp.offset = Offset(vp.offset.x - sy * 64f, vp.offset.y)
                                    ch.consume()
                                }
                            } else if (sx != 0f && abs(sx) > abs(sy)) {
                                // Trackpad two-finger swipe: keep it as a pan instead of a zoom.
                                recordViewport(force = false)
                                vp.offset = Offset(vp.offset.x - sx * 64f, vp.offset.y)
                                ch.consume()
                            } else if (sy != 0f) {
                                // Plain wheel zooms around the pointer; Ctrl/Cmd + wheel does the same,
                                // and platforms that map trackpad pinch to Ctrl+wheel zoom smoothly too.
                                val dy = sy.coerceIn(-6f, 6f)
                                val factor = 1.14f.pow(-dy)
                                if (factor > 1.001f || factor < 0.999f) {
                                    recordViewport(force = false)
                                    zoomBy(factor, ch.position, record = false)
                                    ch.consume()
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                // Initial pass: track activity, mouse side buttons (view history), right-click
                // context menu on a topic, and right-drag box zoom on empty canvas / middle drag.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        activity[0] = nowMillis()
                        if (state.canvasIdle) state.canvasIdle = false
                        when (e.type) {
                            PointerEventType.Press -> {
                                val ch = e.changes.firstOrNull()
                                when {
                                    e.buttons.isBackPressed -> {
                                        historyBack()
                                        ch?.consume()
                                    }
                                    e.buttons.isForwardPressed -> {
                                        historyForward()
                                        ch?.consume()
                                    }
                                    e.buttons.isSecondaryPressed && ch != null -> {
                                        val w = (ch.position - vp.offset) / vp.scale
                                        val hit = layoutState.value.hitTest(w.x, w.y)
                                        if (hit != null) {
                                            state.select(hit.id)
                                            menuFor = hit.id
                                            menuPos = ch.position
                                            boxStart = null
                                            boxEnd = null
                                        } else {
                                            menuFor = null
                                            boxStart = ch.position
                                            boxEnd = ch.position
                                        }
                                        ch.consume()
                                    }
                                }
                            }
                            PointerEventType.Move -> {
                                val start = boxStart
                                if (start != null && e.buttons.isSecondaryPressed) {
                                    val ch = e.changes.firstOrNull()
                                    if (ch != null) {
                                        boxEnd = ch.position
                                        ch.consume()
                                    }
                                }
                            }
                            PointerEventType.Release -> {
                                val start = boxStart
                                if (start != null) {
                                    val end = boxEnd ?: start
                                    boxStart = null
                                    boxEnd = null
                                    applyBoxZoom(start, end)
                                    e.changes.forEach { it.consume() }
                                }
                            }
                            PointerEventType.Exit -> {
                                boxStart = null
                                boxEnd = null
                            }
                            else -> {}
                        }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(themeState.value.bg.toColor())
            withTransform({
                translate(vp.offset.x, vp.offset.y)
                scale(vp.scale, vp.scale, pivot = Offset.Zero)
            }) {
                val s = vp.scale
                // Only draw what is (almost) on screen: big maps stay smooth.
                val visibleWorld = RectF(-vp.offset.x / s, -vp.offset.y / s, size.width / s, size.height / s).inflate(120f)
                drawMindMap(
                    layoutState.value, themeState.value, measurer,
                    DrawOptions(
                        selectedIds = setOfNotNull(state.selectedId),
                        editingId = state.editingId,
                        searchMatch = searchMatches,
                        structure = layoutState.value.structure,
                        viewport = visibleWorld
                    )
                )
            }
        }

        // Rubber-band zoom rectangle (right-drag on empty canvas).
        val bs = boxStart
        val be = boxEnd
        if (bs != null && be != null && (abs(be.x - bs.x) > 2f || abs(be.y - bs.y) > 2f)) {
            Canvas(Modifier.fillMaxSize()) {
                val x = min(bs.x, be.x)
                val y = min(bs.y, be.y)
                val w = abs(be.x - bs.x)
                val h = abs(be.y - bs.y)
                drawRect(Brand.Indigo.copy(alpha = 0.12f), topLeft = Offset(x, y), size = Size(w, h))
                drawRect(
                    Brand.Indigo,
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                    )
                )
            }
        }

        if (editNode != null) {
            TopicEditor(editNode, theme, vp, state)
        }

        if (mapOutOfView) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolButton(L("回到导图"), onClick = { fit(record = true) }, accent = Brand.Indigo)
            }
        }

        // Zoom controls fade with pointer inactivity but stay fully visible while the map is lost.
        val zoomAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (state.canvasIdle && !mapOutOfView) 0.62f else 1f,
            animationSpec = tween(320), label = "zoomAlpha"
        )
        val canZoomOut = vp.scale > 0.121f
        val canZoomIn = vp.scale < 3.99f
        Row(
            Modifier.align(Alignment.BottomEnd).padding(14.dp)
                .graphicsLayer { alpha = zoomAlpha }
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HoverTip(L("视图后退（Alt+← / 鼠标侧键）")) {
                ToolButton("←", enabled = backStack.isNotEmpty(), onClick = { historyBack() })
            }
            HoverTip(L("视图前进（Alt+→ / 鼠标侧键）")) {
                ToolButton("→", enabled = forwardStack.isNotEmpty(), onClick = { historyForward() })
            }
            HSpace(2.dp)
            HoverTip(if (canZoomOut) L("缩小（滚轮向下 / Ctrl+-）") else L("已到最小缩放")) {
                ToolButton("−", enabled = canZoomOut, onClick = {
                    zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f), record = true)
                })
            }
            Box {
                HoverTip(L("缩放比例 · 点击选择预设")) {
                    ToolButton(
                        "${(vp.scale * 100).roundToInt()}% ▾",
                        onClick = { zoomMenuOpen = true },
                        modifier = Modifier.width(86.dp)
                    )
                }
                DropdownMenu(expanded = zoomMenuOpen, onDismissRequest = { zoomMenuOpen = false }) {
                    listOf(50, 75, 100, 125, 150, 200).forEach { pct ->
                        DropdownMenuItem(
                            text = { Text("${pct}%", fontSize = 13.sp) },
                            onClick = {
                                zoomMenuOpen = false
                                zoomToScale(pct / 100f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
                            }
                        )
                    }
                    CtxItem(L("适应画布"), "Ctrl+1") {
                        zoomMenuOpen = false
                        fit(record = true)
                    }
                    CtxItem(L("适应选中分支"), "Ctrl+2", enabled = state.selectedId != null) {
                        zoomMenuOpen = false
                        state.requestFitSelected()
                    }
                }
            }
            HoverTip(if (canZoomIn) L("放大（滚轮向上 / Ctrl+=）") else L("已到最大缩放")) {
                ToolButton("＋", enabled = canZoomIn, onClick = {
                    zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f), record = true)
                })
            }
            HSpace(2.dp)
            HoverTip(L("恢复 100%（Ctrl+0）")) {
                ToolButton("100%", onClick = { zoomTo100(record = true) })
            }
            HoverTip(L("适应画布（Ctrl+1）")) {
                ToolButton(L("适应"), onClick = { fit(record = true) })
            }
            HoverTip(L("适应选中分支（Ctrl+2）")) {
                ToolButton(L("选中"), enabled = state.selectedId != null, onClick = { state.requestFitSelected() })
            }
        }

        // Corner minimap: click or drag to jump across large maps.
        if (platformName() != "Android" && canvasSize.width >= 640 && canvasSize.height >= 360) {
            val miniAlpha by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (state.canvasIdle) 0.64f else 0.94f,
                animationSpec = tween(320), label = "miniAlpha"
            )
            HoverTip(
                L("小地图 · 点击或拖动快速定位"),
                Modifier.align(Alignment.TopEnd).padding(14.dp).graphicsLayer { alpha = miniAlpha }
            ) {
                CanvasMinimap(
                    layout = layout,
                    theme = theme,
                    vp = vp,
                    canvasSize = canvasSize,
                    modifier = Modifier.width(176.dp).height(116.dp),
                    onJump = { wx, wy ->
                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                            recordViewport(force = false)
                            vp.offset = Offset(
                                canvasSize.width / 2f - wx * vp.scale,
                                canvasSize.height / 2f - wy * vp.scale
                            )
                        }
                    }
                )
            }
        }

        // Right-click context menu anchored at the pointer position.
        val menuId = menuFor
        if (menuId != null) {
            val topic = state.sheet.root.findById(menuId)
            val parent = state.sheet.root.findParentOf(menuId)
            val idx = parent?.indexOfChild(menuId) ?: -1
            val canUp = parent != null && idx > 0
            val canDown = parent != null && idx >= 0 && parent.children.size > idx + 1
            val density = LocalDensity.current.density
            val estimatedMenuW = 220f * density
            val estimatedMenuH = 300f * density
            val clampedX = menuPos.x.coerceIn(8f, (canvasSize.width - estimatedMenuW - 8f).coerceAtLeast(8f))
            val clampedY = menuPos.y.coerceIn(8f, (canvasSize.height - estimatedMenuH - 8f).coerceAtLeast(8f))
            Box(
                Modifier
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .size(1.dp)
            ) {
                DropdownMenu(expanded = true, onDismissRequest = { menuFor = null }) {
                    CtxItem(L("添加子主题"), "Tab") { menuFor = null; state.select(menuId); state.addChild() }
                    CtxItem(L("添加同级主题"), "Enter") { menuFor = null; state.select(menuId); state.addSibling() }
                    CtxItem(L("重命名"), "F2") { menuFor = null; state.startEdit(menuId) }
                    if (topic != null && topic.children.isNotEmpty()) {
                        CtxItem(if (topic.collapsed) L("展开分支") else L("折叠分支"), "") {
                            menuFor = null; state.toggleCollapse(menuId)
                        }
                    }
                    CtxItem(L("上移"), "", enabled = canUp) { menuFor = null; state.select(menuId); state.moveSelected(-1) }
                    CtxItem(L("下移"), "", enabled = canDown) { menuFor = null; state.select(menuId); state.moveSelected(1) }
                    // Keep it clickable for the root so the toast can explain why it cannot be deleted.
                    CtxItem(if (menuId == state.sheet.root.id) L("删除（中心主题受保护）") else L("删除"), "Del") {
                        menuFor = null; state.select(menuId); state.deleteSelected()
                    }
                }
            }
        }
    }
}

@Composable
private fun CanvasMinimap(
    layout: MapLayout,
    theme: MindTheme,
    vp: ViewportState,
    canvasSize: IntSize,
    modifier: Modifier = Modifier,
    onJump: (Float, Float) -> Unit
) {
    val bounds = remember(layout.bounds) { layout.bounds.inflate(60f) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
            .border(
                1.dp,
                if (hovered) Brand.Indigo.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.85f),
                shape
            )
            .hoverable(interaction)
            .padding(4.dp)
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(bounds, canvasSize) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            val ch = e.changes.firstOrNull() ?: continue
                            if ((e.type == PointerEventType.Press || e.type == PointerEventType.Move) &&
                                e.buttons.isPrimaryPressed
                            ) {
                                val t = miniTransform(size.width.toFloat(), size.height.toFloat(), bounds)
                                if (t.k > 0f) {
                                    val wx = ((ch.position.x - t.ox) / t.k).coerceIn(bounds.x, bounds.right)
                                    val wy = ((ch.position.y - t.oy) / t.k).coerceIn(bounds.y, bounds.bottom)
                                    onJump(wx, wy)
                                    ch.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val t = miniTransform(size.width, size.height, bounds)
            if (t.k <= 0f) return@Canvas
            for (n in layout.nodes) {
                val x = t.ox + n.x * t.k
                val y = t.oy + n.y * t.k
                val rw = max(2.5f, n.w * t.k)
                val rh = max(2f, n.h * t.k)
                val col = Renderer.nodeFill(n, theme).toColor()
                val alpha = when (n.depth) {
                    0 -> 1f
                    1 -> 0.95f
                    else -> 0.72f
                }
                drawRoundRect(
                    color = col.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(min(2f, rh / 2f), min(2f, rh / 2f))
                )
            }
            if (canvasSize.width > 0 && canvasSize.height > 0 && vp.scale > 0f) {
                val vis = RectF(
                    -vp.offset.x / vp.scale,
                    -vp.offset.y / vp.scale,
                    canvasSize.width / vp.scale,
                    canvasSize.height / vp.scale
                )
                val vx1 = (t.ox + vis.x * t.k).coerceIn(0f, size.width)
                val vy1 = (t.oy + vis.y * t.k).coerceIn(0f, size.height)
                val vx2 = (t.ox + vis.right * t.k).coerceIn(0f, size.width)
                val vy2 = (t.oy + vis.bottom * t.k).coerceIn(0f, size.height)
                if (vx2 > vx1 && vy2 > vy1) {
                    drawRect(
                        Brand.Indigo.copy(alpha = 0.12f),
                        topLeft = Offset(vx1, vy1),
                        size = Size(vx2 - vx1, vy2 - vy1)
                    )
                    drawRect(
                        Brand.Indigo,
                        topLeft = Offset(vx1, vy1),
                        size = Size(vx2 - vx1, vy2 - vy1),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
private fun CtxItem(
    label: String,
    shortcut: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 13.sp)
                if (shortcut.isNotEmpty()) {
                    Spacer(Modifier.weight(1f))
                    HSpace(16.dp)
                    Text(
                        shortcut, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }
        },
        onClick = onClick,
        enabled = enabled
    )
}

@Composable
private fun TopicEditor(node: MapNode, theme: MindTheme, vp: ViewportState, state: EditorState) {
    var tfv by remember(node.id) {
        val draft = state.editingDraft
        mutableStateOf(TextFieldValue(draft, selection = TextRange(0, draft.length)))
    }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val textColor = Renderer.nodeTextColor(node, theme).toColor()
    val isTable = state.sheet.structure == StructureType.TREE_TABLE
    // Canvas world units are raw pixels, while dp/sp are scaled by the display density.
    // Convert so the in-place editor covers the node exactly on HiDPI screens.
    val d = LocalDensity.current.density
    val shape = RoundedCornerShape((Renderer.cornerOf(node) / d).dp)
    Box(
        Modifier
            .graphicsLayer {
                translationX = node.x * vp.scale + vp.offset.x
                translationY = node.y * vp.scale + vp.offset.y
                scaleX = vp.scale
                scaleY = vp.scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .width((node.w / d).dp)
            .height((node.h / d).dp)
            .clip(shape)
            .background(Renderer.nodeFill(node, theme).toColor())
            .border((2f / d).dp, theme.selection.toColor(), shape)
    ) {
        BasicTextField(
            value = tfv,
            onValueChange = {
                tfv = it
                state.editingDraft = it.text
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = ((if (isTable) 10f else 6f) / d).dp)
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { e ->
                    when {
                        e.type == KeyEventType.KeyDown && e.key == Key.Enter && !e.isShiftPressed -> {
                            state.commitEdit(); true
                        }
                        e.type == KeyEventType.KeyDown && e.key == Key.Escape -> {
                            state.cancelEdit(); true
                        }
                        else -> false
                    }
                },
            textStyle = TextStyle(
                color = textColor,
                fontSize = (node.fontSize / d).sp,
                fontWeight = if (node.bold) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = (node.fontSize * 1.34f / d).sp,
                textAlign = if (isTable) TextAlign.Start else TextAlign.Center
            ),
            cursorBrush = SolidColor(theme.selection.toColor()),
            singleLine = false,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { state.commitEdit() }),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = if (isTable) Alignment.CenterStart else Alignment.Center
                ) { inner() }
            }
        )
    }
    LaunchedEffect(node.id) {
        focusRequester.requestFocus()
    }
}