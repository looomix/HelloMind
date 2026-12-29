package com.hellomind.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.input.pointer.isCtrlPressed as pointerCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed as pointerMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed as pointerShiftPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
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
import com.hellomind.app.model.findById
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.indexOfChild
import com.hellomind.app.model.toColor
import com.hellomind.app.platform.nowMillis
import com.hellomind.app.render.DrawOptions
import com.hellomind.app.render.Renderer
import com.hellomind.app.render.drawMindMap
import com.hellomind.app.state.EditorState
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class ViewportState {
    var scale by mutableStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
}

private const val IDLE_AFTER_MILLIS = 2200L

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

    val activity = remember { longArrayOf(nowMillis()) }
    var pressing by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var menuPos by remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(Unit) {
        onDispose { state.canvasIdle = false }
    }

    // Always pass/read `canvasSize` directly (never a rememberUpdatedState snapshot): fit() is
    // also called from onSizeChanged, where the snapshot would still hold the previous size.
    fun fit(sz: IntSize = canvasSize) {
        if (sz.width <= 0 || sz.height <= 0) return
        val b = layoutState.value.bounds
        if (b.w <= 0f || b.h <= 0f) return
        val sc = (min(sz.width / b.w, sz.height / b.h) * 0.94f).coerceIn(0.12f, 1.05f)
        vp.scale = sc
        vp.offset = Offset((sz.width - b.w * sc) / 2f - b.x * sc, (sz.height - b.h * sc) / 2f - b.y * sc)
    }

    fun zoomBy(factor: Float, pivot: Offset) {
        val old = vp.scale
        val ns = (old * factor).coerceIn(0.12f, 4f)
        val k = ns / old
        vp.offset = pivot - (pivot - vp.offset) * k
        vp.scale = ns
    }

    fun zoomTo100(sz: IntSize = canvasSize) {
        if (sz.width <= 0 || sz.height <= 0) return
        val b = layoutState.value.bounds
        vp.scale = 1f
        vp.offset = Offset(sz.width / 2f - b.cx, sz.height / 2f - b.cy)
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
    LaunchedEffect(state.fitToken) { fit() }

    // Search jump / outline focus: glide to the node, and don't zoom out below a readable 80%.
    LaunchedEffect(state.focusToken) {
        val id = state.focusId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) return@LaunchedEffect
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
        val ns = vp.scale.coerceAtLeast(1f)
        vp.scale = ns
        panTo(Offset(sz.width / 2f - (n.x + n.w / 2f) * ns, sz.height / 2f - (n.y + n.h / 2f) * ns))
    }

    LaunchedEffect(state.zoomInToken) {
        if (state.zoomInToken > 0 && canvasSize.width > 0 && canvasSize.height > 0) {
            zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
        }
    }
    LaunchedEffect(state.zoomOutToken) {
        if (state.zoomOutToken > 0 && canvasSize.width > 0 && canvasSize.height > 0) {
            zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
        }
    }
    LaunchedEffect(state.zoomResetToken) {
        if (state.zoomResetToken > 0) zoomTo100()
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
                    fit(sz)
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
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val old = vp.scale
                    val ns = (old * zoom).coerceIn(0.12f, 4f)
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
                            if (mods.pointerCtrlPressed || mods.pointerMetaPressed) {
                                // Ctrl/Cmd + wheel (or trackpad pinch): zoom around the pointer.
                                val dy = ch.scrollDelta.y.coerceIn(-6f, 6f)
                                if (dy != 0f) {
                                    // Scale proportional to the scroll amount so high-precision wheels
                                    // and trackpads zoom smoothly instead of jumping several steps per tick.
                                    val factor = 1.14f.pow(-dy)
                                    if (factor > 1.001f || factor < 0.999f) {
                                        zoomBy(factor, ch.position)
                                        ch.consume()
                                    }
                                }
                            } else {
                                // Plain wheel pans vertically; Shift + wheel pans horizontally.
                                val sy = ch.scrollDelta.y
                                val sx = ch.scrollDelta.x
                                val panY = if (mods.pointerShiftPressed) 0f else sy
                                val panX = if (mods.pointerShiftPressed) sy else sx
                                if (panX != 0f || panY != 0f) {
                                    vp.offset = Offset(vp.offset.x - panX * 64f, vp.offset.y - panY * 64f)
                                    ch.consume()
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                // Initial pass: track activity for idle fading, the hand cursor while dragging, and
                // open the node context menu on right-click without letting the gesture detectors
                // also treat it as a tap / pan.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        activity[0] = nowMillis()
                        if (state.canvasIdle) state.canvasIdle = false
                        when (e.type) {
                            PointerEventType.Press -> {
                                pressing = true
                                if (e.buttons.isSecondaryPressed) {
                                    val ch = e.changes.firstOrNull()
                                    if (ch != null) {
                                        val w = (ch.position - vp.offset) / vp.scale
                                        val hit = layoutState.value.hitTest(w.x, w.y)
                                        if (hit != null) {
                                            state.select(hit.id)
                                            menuFor = hit.id
                                            menuPos = ch.position
                                        } else {
                                            menuFor = null
                                        }
                                        ch.consume()
                                    }
                                }
                            }
                            PointerEventType.Release, PointerEventType.Exit -> pressing = false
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
                ToolButton("回到导图", onClick = { fit() }, accent = Brand.Indigo)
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
            HoverTip(if (canZoomOut) "缩小（Ctrl+-）" else "已到最小缩放") {
                ToolButton("−", enabled = canZoomOut, onClick = {
                    zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
                })
            }
            // The percentage doubles as a reset-to-100% button so the zoom readout never duplicates a label.
            HoverTip("点击恢复 100%（Ctrl+0）") {
                ToolButton(
                    "${(vp.scale * 100).toInt()}%",
                    onClick = { zoomTo100() },
                    modifier = Modifier.width(56.dp)
                )
            }
            HoverTip(if (canZoomIn) "放大（Ctrl+=）" else "已到最大缩放") {
                ToolButton("＋", enabled = canZoomIn, onClick = {
                    zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
                })
            }
            HoverTip("适应画布（Ctrl+1）") {
                ToolButton("适应", onClick = { fit() })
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
                    CtxItem("添加子主题", "Tab") { menuFor = null; state.select(menuId); state.addChild() }
                    CtxItem("添加同级主题", "Enter") { menuFor = null; state.select(menuId); state.addSibling() }
                    CtxItem("重命名", "F2") { menuFor = null; state.startEdit(menuId) }
                    if (topic != null && topic.children.isNotEmpty()) {
                        CtxItem(if (topic.collapsed) "展开分支" else "折叠分支", "") {
                            menuFor = null; state.toggleCollapse(menuId)
                        }
                    }
                    CtxItem("上移", "", enabled = canUp) { menuFor = null; state.select(menuId); state.moveSelected(-1) }
                    CtxItem("下移", "", enabled = canDown) { menuFor = null; state.select(menuId); state.moveSelected(1) }
                    // Keep it clickable for the root so the toast can explain why it cannot be deleted.
                    CtxItem(if (menuId == state.sheet.root.id) "删除（中心主题受保护）" else "删除", "Del") {
                        menuFor = null; state.select(menuId); state.deleteSelected()
                    }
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
