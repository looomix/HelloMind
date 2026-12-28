package com.hellomind.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapNode
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.toColor
import com.hellomind.app.render.DrawOptions
import com.hellomind.app.render.Renderer
import com.hellomind.app.render.drawMindMap
import com.hellomind.app.state.EditorState
import kotlin.math.min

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
    modifier: Modifier = Modifier,
    onInteract: () -> Unit = {}
) {
    val vp = remember { ViewportState() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val measurer = rememberTextMeasurer()
    val layoutState = rememberUpdatedState(layout)
    val themeState = rememberUpdatedState(theme)
    val focusManager = LocalFocusManager.current

    fun fit() {
        val sz = canvasSize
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

    LaunchedEffect(state.fitToken, canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) fit()
    }

    LaunchedEffect(state.focusToken) {
        val id = state.focusId ?: return@LaunchedEffect
        val n = layoutState.value.node(id) ?: return@LaunchedEffect
        if (canvasSize.width > 0) {
            vp.offset = Offset(
                canvasSize.width / 2f - (n.x + n.w / 2f) * vp.scale,
                canvasSize.height / 2f - (n.y + n.h / 2f) * vp.scale
            )
        }
    }

    val editNode = state.editingId?.let { layout.node(it) }

    Box(
        modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        onInteract()
                        if (state.editingId != null) state.commitEdit()
                        val w = (pos - vp.offset) / vp.scale
                        val hit = layoutState.value.hitTest(w.x, w.y)
                        if (hit != null) state.select(hit.id) else state.select(null)
                    },
                    onDoubleTap = { pos ->
                        onInteract()
                        val w = (pos - vp.offset) / vp.scale
                        val hit = layoutState.value.hitTest(w.x, w.y)
                        if (hit != null) state.startEdit(hit.id)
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
                            val dy = ch.scrollDelta.y
                            if (dy != 0f) {
                                zoomBy(if (dy > 0f) 0.88f else 1.14f, ch.position)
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
                drawMindMap(
                    layoutState.value, themeState.value, measurer,
                    DrawOptions(
                        selectedIds = setOfNotNull(state.selectedId),
                        editingId = state.editingId,
                        searchMatch = searchMatches,
                        structure = layoutState.value.structure
                    )
                )
            }
        }

        if (editNode != null) {
            TopicEditor(editNode, theme, vp, state)
        }

        // Zoom controls
        Row(
            Modifier.align(Alignment.BottomEnd).padding(14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolButton("−", onClick = { zoomBy(0.85f, Offset(canvasSize.width / 2f, canvasSize.height / 2f)) })
            Text(
                "${(vp.scale * 100).toInt()}%",
                modifier = Modifier.width(48.dp),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ToolButton("＋", onClick = { zoomBy(1.18f, Offset(canvasSize.width / 2f, canvasSize.height / 2f)) })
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
                textAlign = if (isTable || node.depth == 0 && false) TextAlign.Start else TextAlign.Center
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
