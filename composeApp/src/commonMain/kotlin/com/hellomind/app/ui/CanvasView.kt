package com.hellomind.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed as pointerCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed as pointerMetaPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed as pointerShiftPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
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
    var pressing by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var menuPos by remember { mutableStateOf(Offset.Zero) }
    var activityTick by remember { mutableStateOf(0) }
    val panAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }

    LaunchedEffect(activityTick) {
        state.canvasIdle = false
        delay(2200)
        state.canvasIdle = true
    }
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

    suspend fun smoothPanTo(target: Offset) {
        panAnim.snapTo(vp.offset)
        panAnim.animateTo(target, animationSpec = tween(170, easing = FastOutSlowInEasing)) {
            vp.offset = value
        }
    }

    suspend fun centerOn(node: MapNode, minScale: Float) {
        val sz = canvasSize
        if (sz.width <= 0 || sz.height <= 0) return
        if (vp.scale < minScale) {
            zoomBy(minScale / vp.scale, Offset(sz.width / 2f, sz.height / 2f))
        }
        val target = Offset(
            sz.width / 2f - (node.x + node.w / 2f) * vp.scale,
            sz.height / 2f - (node.y + node.h / 2f) * vp.scale
        )
        smoothPanTo(target)
    }

    // Only explicit "fit" requests re-fit the viewport — window resizes / the soft keyboard
    // must not move the canvas out from under the user.
    LaunchedEffect(state.fitToken) { fit() }

    // Search / outline jump: at least 80% zoom and a short eased pan so the target stays trackable.
    LaunchedEffect(state.focusToken) {
        if (state.focusToken == 0) return@LaunchedEffect
        val id = state.focusId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        centerOn(n, 0.8f)
    }

    // Keyboard zoom requests (Ctrl+= / Ctrl+- / Ctrl+0).
    LaunchedEffect(state.zoomInToken) {
        if (state.zoomInToken > 0) zoomBy(1.15f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
    }
    LaunchedEffect(state.zoomOutToken) {
        if (state.zoomOutToken > 0) zoomBy(1f / 1.15f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
    }
    LaunchedEffect(state.zoomResetToken) {
        if (state.zoomResetToken > 0) zoomTo100()
    }
    // F: bring the selected node into the middle at 100% (never zooming out below 1.0).
    LaunchedEffect(state.focusSelectedToken) {
        if (state.focusSelectedToken == 0) return@LaunchedEffect
        val id = state.selectedId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        centerOn(n, 1f)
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
            .pointerHoverIcon(if (pressing) PointerIcon.Hand else PointerIcon.Default)
            .onSizeChanged { sz ->
                val old = canvasSize
                // Panels animate open/closed: keep the map's visual centre steady by compensating
                // half of the width delta instead of letting it slide under the side panel.
                if (old.width > 0 && sz.width != old.width) {
                    vp.offset = vp.offset + Offset((sz.width - old.width) / 2f, 0f)
                }
                canvasSize = sz
                // First time the canvas gets a real size: frame the whole map.
                if (!initialFitDone && sz.width > 0 && sz.height > 0) {
                    initialFitDone = true
                    fit(sz)
                }
            }
            .pointerInput(Unit) {
                // Initial pass: track pointer activity (floating chrome fade), pressed hand cursor,
                // and right-click context menu before child/gesture detectors see the event.
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Press || e.type == PointerEventType.Release ||
                            e.type == PointerEventType.Move || e.type == PointerEventType.Scroll
                        ) {
                            activityTick++
                            state.canvasIdle = false
                        }
                        when (e.type) {
                            PointerEventType.Press -> {
                                pressing = true
                                if (e.buttons.isSecondaryPressed) {
                                    val pos = e.changes.firstOrNull()?.position
                                    if (pos != null) {
                                        val w = (pos - vp.offset) / vp.scale
                                        val hit = layoutState.value.hitTest(w.x, w.y)
                                        if (hit != null) {
                                            state.select(hit.id)
                                            menuFor = hit.id
                                            menuPos = pos
                                            e.changes.forEach { it.consume() }
                                        } else {
                                            menuFor = null
                                        }
                                    }
                                }
                            }
                            PointerEventType.Release -> pressing = false
                            PointerEventType.Exit -> pressing = false
                            else -> {}
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        menuFor = null
                        if (state.editingId != null) state.commitEdit()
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
                            // Double-clicking empty canvas commits any edit and clears the selection.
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
                            val delta = ch.scrollDelta
                            if (mods.pointerCtrlPressed || mods.pointerMetaPressed) {
                                val dy = delta.y
                                if (dy != 0f) {
                                    // Scale proportional to the scroll amount so high-precision wheels
                                    // and trackpads zoom smoothly instead of jumping several steps per tick.
                                    val factor = 1.14f.pow(-dy.coerceIn(-6f, 6f))
                                    if (factor > 1.001f || factor < 0.999f) {
                                        zoomBy(factor, ch.position)
                                        ch.consume()
                                    }
                                }
                            } else if (mods.pointerShiftPressed) {
                                val dx = if (delta.x != 0f) delta.x else delta.y
                                if (dx != 0f) {
                                    vp.offset = vp.offset - Offset(dx * 64f, 0f)
                                    ch.consume()
                                }
                            } else if (delta.x != 0f || delta.y != 0f) {
                                vp.offset = vp.offset - delta * 64f
                                ch.consume()
                            }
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

        // Right-click context menu anchored at the click position.
        val ctxId = menuFor
        if (ctxId != null) {
            val topic = state.sheet.root.findById(ctxId)
            if (topic != null) {
                val parent = state.sheet.root.findParentOf(ctxId)
                val idx = parent?.indexOfChild(ctxId) ?: -1
                val canUp = parent != null && idx > 0
                val canDown = parent != null && idx >= 0 && idx < parent.children.size - 1
                val isRoot = ctxId == state.sheet.root.id
                Box(
                    Modifier
                        .offset { IntOffset(menuPos.x.roundToInt(), menuPos.y.roundToInt()) }
                        .size(1.dp)
                ) {
                    DropdownMenu(expanded = true, onDismissRequest = { menuFor = null }) {
                        DropdownMenuItem(text = { Text("添加子主题", fontSize = 13.sp) }, onClick = {
                            menuFor = null; state.select(ctxId); state.addChild()
                        })
                        DropdownMenuItem(text = { Text("添加同级主题", fontSize = 13.sp) }, onClick = {
                            menuFor = null; state.select(ctxId); state.addSibling()
                        })
                        DropdownMenuItem(text = { Text("重命名", fontSize = 13.sp) }, onClick = {
                            menuFor = null; state.select(ctxId); state.startEdit(ctxId)
                        })
                        if (topic.children.isNotEmpty()) {
                            DropdownMenuItem(text = { Text(if (topic.collapsed) "展开分支" else "折叠分支", fontSize = 13.sp) }, onClick = {
                                menuFor = null; state.select(ctxId); state.toggleCollapse()
                            })
                        }
                        DropdownMenuItem(
                            text = { Text("上移", fontSize = 13.sp, color = if (canUp) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)) },
                            enabled = canUp,
                            onClick = { menuFor = null; state.select(ctxId); state.moveSelected(-1) }
                        )
                        DropdownMenuItem(
                            text = { Text("下移", fontSize = 13.sp, color = if (canDown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)) },
                            enabled = canDown,
                            onClick = { menuFor = null; state.select(ctxId); state.moveSelected(1) }
                        )
                        DropdownMenuItem(
                            text = { Text("删除", fontSize = 13.sp, color = if (isRoot) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f) else MaterialTheme.colorScheme.error) },
                            enabled = !isRoot,
                            onClick = { menuFor = null; state.select(ctxId); state.deleteSelected() }
                        )
                    }
                }
            }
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

        // Zoom controls fade while idle so they never permanently cover map nodes.
        val zoomAlpha by animateFloatAsState(
            targetValue = if (state.canvasIdle) 0.32f else 1f,
            animationSpec = tween(320), label = "zoomAlpha"
        )
        Row(
            Modifier.align(Alignment.BottomEnd).padding(14.dp)
                .graphicsLayer { alpha = zoomAlpha }
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolButton("−", onClick = {
                zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
            })
            // The percentage doubles as a reset-to-100% button so the zoom readout never duplicates a label.
            ToolButton(
                "${(vp.scale * 100).toInt()}%",
                onClick = { zoomTo100() },
                modifier = Modifier.width(56.dp)
            )
            ToolButton("＋", onClick = {
                zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f))
            })
            ToolButton("适应画布", onClick = { fit() })
        }
    }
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
    val d = androidx.compose.ui.platform.LocalDensity.current.density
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
