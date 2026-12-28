package com.hellomind.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.MARKER_PALETTE
import com.hellomind.app.model.MIND_COLORS
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Structures
import com.hellomind.app.model.Summary
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.countAll
import com.hellomind.app.model.filterVisible
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.indexOfChild
import com.hellomind.app.model.mapAll
import com.hellomind.app.model.withDepth
import com.hellomind.app.state.EditorState

private data class Row(val topic: Topic, val depth: Int)

private fun Topic.hasExpandedBranch(): Boolean =
    (!collapsed && children.isNotEmpty()) || children.any { it.hasExpandedBranch() }

@Composable
fun OutlinePanel(state: EditorState, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null, onCollapse: (() -> Unit)? = null) {
    val rows = remember(state.sheet) { state.sheet.root.filterVisible().withDepth() }
    var editingRowId by remember(state.sheet) { mutableStateOf<String?>(null) }
    var editingDraft by remember(state.sheet) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val anyExpanded = remember(state.sheet.root) { state.sheet.root.children.any { it.hasExpandedBranch() } }
    val canCollapseAll = remember(state.sheet.root) { state.sheet.root.children.any { it.children.isNotEmpty() } }

    // Keep the selected outline row visible when selection changes via canvas / search jump.
    LaunchedEffect(state.selectedId, rows.size) {
        val id = state.selectedId ?: return@LaunchedEffect
        val idx = rows.indexOfFirst { it.topic.id == id }
        if (idx >= 0) {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo.any { it.index == idx }
            if (!visible) listState.animateScrollToItem((idx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier.background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(32.dp)) {
            Text("大纲视图", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HSpace(8.dp)
            Text("${rows.size} 个主题", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (canCollapseAll) {
                HSpace(4.dp)
                HoverTip(if (anyExpanded) "一键折叠所有分支（可撤销）" else "一键展开所有分支（可撤销）") {
                    MiniButton(if (anyExpanded) "全折" else "全展", onClick = { state.setAllCollapsed(anyExpanded) })
                }
            }
            Spacer(Modifier.weight(1f))
            if (onCollapse != null) {
                HoverTip("收起大纲视图（Alt+1）") { MiniButton("‹", onClick = onCollapse) }
            }
            if (onClose != null) {
                HoverTip("关闭大纲视图") { MiniButton("×", onClick = onClose) }
            }
        }
        HSpace(8.dp)
        if (rows.size <= 1) {
            Text(
                "暂无分支。在画布中按 Tab 添加子主题，或点左下角「＋ 子主题」。",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp, modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(rows, key = { it.topic.id }) { row ->
                    val topic = row.topic
                    val indent = minOf(row.depth, 12) * 10
                    val selected = state.selectedId == topic.id
                    if (editingRowId == topic.id) {
                        // Typing a rename and then collapsing the panel / scrolling the row away must
                        // still keep what was typed instead of silently dropping the draft.
                        DisposableEffect(topic.id) {
                            onDispose {
                                if (editingRowId == topic.id) {
                                    state.renameTopic(topic.id, editingDraft)
                                    editingRowId = null
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 34.dp).background(Brand.Indigo.copy(alpha = 0.08f))
                                .padding(start = (10 + indent).dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SoftTextField(
                                value = editingDraft,
                                onValueChange = { editingDraft = it },
                                singleLine = true,
                                requestFocusOnAppear = true,
                                selectAllOnFocus = true,
                                onEnter = {
                                    state.renameTopic(topic.id, editingDraft)
                                    editingRowId = null
                                },
                                onEscape = { editingRowId = null },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 34.dp)
                                .background(if (selected) Brand.Indigo.copy(alpha = 0.10f) else Color.Transparent)
                                .clip(RoundedCornerShape(6.dp))
                                .pointerInput(topic.id, state.selectedId) {
                                    detectTapGestures(
                                        onTap = {
                                            val editing = editingRowId
                                            if (editing != null && editing != topic.id) {
                                                state.renameTopic(editing, editingDraft)
                                                editingRowId = null
                                            }
                                            state.select(topic.id)
                                            state.requestFocusSelected()
                                        },
                                        onDoubleTap = {
                                            val editing = editingRowId
                                            if (editing != null && editing != topic.id) {
                                                state.renameTopic(editing, editingDraft)
                                            }
                                            state.select(topic.id)
                                            editingDraft = topic.title
                                            editingRowId = topic.id
                                        }
                                    )
                                }
                                .padding(start = 2.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (row.depth > 0) {
                                Box(
                                    Modifier.size(22.dp).clip(CircleShape).clickable(enabled = topic.children.isNotEmpty()) {
                                        state.toggleCollapse(topic.id)
                                    },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (topic.children.isNotEmpty()) {
                                        Text(
                                            if (topic.collapsed) "▶" else "▼",
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.size(8.dp))
                            }
                            HSpace(indent.dp)
                            var hovered by remember { mutableStateOf(false) }
                            val rowInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val rowHovered by rowInteraction.collectIsHoveredAsState()
                            HoverTip(topic.title.ifBlank { ("未命名") }, Modifier.weight(1f)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 7.dp)
                                        .hoverable(rowInteraction),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (topic.collapsed) {
                                        Text("▸ ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        topic.title.ifBlank { if (selected) "（编辑中…）" else "（未命名）" },
                                        fontSize = if (row.depth == 0) 13.5.sp else 13.sp,
                                        fontWeight = if (row.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) Brand.Indigo else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    if (topic.markers.isNotEmpty()) {
                                        HSpace(5.dp)
                                        HoverTip(topic.markers.joinToString(" ") { m -> MARKER_PALETTE.firstOrNull { it.first == m }?.second ?: m }) {
                                            Text(
                                                topic.markers.joinToString(" ") { m -> MARKER_PALETTE.firstOrNull { it.first == m }?.second ?: "•" },
                                                fontSize = 11.sp, color = Brand.Indigo, maxLines = 1
                                            )
                                        }
                                    }
                                    if (topic.note.isNotBlank()) {
                                        HSpace(4.dp)
                                        Text("≡", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (topic.task != null) {
                                        HSpace(4.dp)
                                        Text(
                                            if ((topic.task?.progress ?: 0) >= 100) "✓" else "${topic.task?.progress ?: 0}%",
                                            fontSize = 10.sp,
                                            color = if ((topic.task?.progress ?: 0) >= 100) Brand.Teal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorPanel(state: EditorState, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null, onCollapse: (() -> Unit)? = null) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        val inspectorScroll = rememberScrollState()
        LaunchedEffect(state.selectedId) { inspectorScroll.animateScrollTo(0) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(32.dp)) {
            Text("属性面板", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (onCollapse != null) {
                HoverTip("收起属性面板（Alt+2）") { MiniButton("›", onClick = onCollapse) }
            }
            if (onClose != null) {
                HoverTip("关闭属性面板") { MiniButton("×", onClick = onClose) }
            }
        }
        HSpace(8.dp)
        Column(Modifier.fillMaxSize().verticalScroll(inspectorScroll)) {
            val sel = state.selected
            if (sel == null) {
                Text(
                    "点击画布中的任意主题，即可在这里编辑它的文字、颜色、标记、标签、备注和任务。",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp
                )
            } else {
                val isRoot = sel.id == state.sheet.root.id
                val depth = state.depthOf(sel.id)
                val defaultText = Color(0xFF1E1B3A)
                val currentFill = sel.style?.fill?.let { parseHex(it) } ?: Color.Transparent
                val currentText = sel.style?.textColor?.let { parseHex(it) } ?: defaultText

                val sectionNo = remember(sel.id, sel.labels.size, sel.markers.size, sel.task, sel.note) {
                    var n = 0
                    if (sel.labels.isNotEmpty()) n++
                    if (sel.task != null) n++
                    if (sel.note.isNotBlank()) n++
                    n
                }
                val parent = remember(state.sheet, sel.id, sel.children) { state.sheet.root.findParentOf(sel.id) }
                val childIdx = remember(state.sheet, sel.id) { parent?.indexOfChild(sel.id) ?: -1 }
                val hasBoundary = state.sheet.boundaries.any { sel.id in it.topics }

                SectionLabel(if (isRoot) "中心主题" else "所选主题")
                SoftTextField(
                    value = sel.title,
                    onValueChange = { v -> state.updateSelected("title") { it.copy(title = v) } },
                    placeholder = "主题文字",
                    singleLine = false,
                    onEnter = { state.finishTitleSession() },
                    onFocusLost = { state.finishTitleSession() },
                    modifier = Modifier.fillMaxWidth()
                )
                HSpace(12.dp)

                HintRow("字号") {
                    MiniButton("−", onClick = { state.setFontSize(((sel.style?.fontSize ?: 16) - 2).coerceAtLeast(10)) })
                    Text(
                        "${sel.style?.fontSize ?: 16}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(30.dp), color = MaterialTheme.colorScheme.onSurface
                    )
                    MiniButton("+", onClick = { state.setFontSize(((sel.style?.fontSize ?: 16) + 2).coerceAtMost(44)) })
                    Spacer(Modifier.width(8.dp))
                    val isBold = sel.style?.bold ?: (depth <= 1)
                    HoverTip(if (isBold) "取消加粗（粗体 / 恢复默认）" else "设为加粗（粗体 / 恢复默认）") {
                        val shape = RoundedCornerShape(8.dp)
                        Box(
                            Modifier.clip(shape).background(if (isBold) Brand.Indigo.copy(alpha = 0.14f) else Color.Transparent)
                                .border(1.dp, if (isBold) Brand.Indigo else MaterialTheme.colorScheme.outline, shape)
                                .clickable { state.toggleBold() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("B 加粗", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isBold) Brand.Indigo else MaterialTheme.colorScheme.onSurface) }
                    }
                    Spacer(Modifier.width(4.dp))
                    HoverTip("清除字号与加粗，恢复主题默认样式") {
                        MiniButton("默认", onClick = { state.resetFontStyle() })
                    }
                }
                HSpace(12.dp)

                SectionLabel("文字颜色")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ColorDot(defaultText, selected = sel.style?.textColor == null, size = 24, onClick = { state.setTextColor(null) })
                    listOf("#1E1B3A", "#3730A3", "#6D28D9", "#9333EA", "#E14B4B", "#1D9E75", "#D97706", "#C026D3").forEach { hex ->
                        ColorDot(parseHex(hex), selected = sel.style?.textColor == hex, size = 24, onClick = { state.setTextColor(hex) })
                    }
                }
                HSpace(12.dp)

                SectionLabel("填充颜色")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shape = RoundedCornerShape(50)
                    HoverTip("透明 / 使用主题默认填充") {
                        Box(
                            Modifier.size(24.dp).clip(shape).background(MaterialTheme.colorScheme.surface)
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, shape)
                                .clickable { state.setFill(null) },
                            contentAlignment = Alignment.Center
                        ) { Text("/", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    listOf("#7C6CF6", "#8B7BF8", "#4D96F5", "#22B8A6", "#F5A83C", "#F06B7A", "#C9CBF7", "#FFFFFF", "#1E1B3A").forEach { hex ->
                        ColorDot(parseHex(hex), selected = sel.style?.fill == hex, size = 24, onClick = { state.setFill(hex) })
                    }
                }
                HSpace(12.dp)

                SectionLabel("标记")
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    MARKER_PALETTE.forEach { (m, glyph, name) ->
                        val on = m in sel.markers
                        val shape = RoundedCornerShape(8.dp)
                        HoverTip(name) {
                            Box(
                                Modifier.size(30.dp).clip(shape)
                                    .background(if (on) Brand.Indigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                                    .border(if (on) 1.5.dp else 1.dp, if (on) Brand.Indigo else MaterialTheme.colorScheme.outline, shape)
                                    .clickable { state.toggleMarker(m) },
                                contentAlignment = Alignment.Center
                            ) { Text(glyph, fontSize = 13.sp) }
                        }
                    }
                }
                HSpace(14.dp)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        SectionLabel("结构")
                        var open by remember(sel.id) { mutableStateOf(false) }
                        CollapsibleSummary(
                            text = state.sheet.structure.label,
                            open = open, onToggle = { open = !open },
                            leading = { Text("结构", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Structures.forEach { s ->
                                    val on = s == state.sheet.structure
                                    val shape = RoundedCornerShape(10.dp)
                                    Box(
                                        Modifier.fillMaxWidth().clip(shape)
                                            .background(if (on) Brand.Indigo.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
                                            .border(1.dp, if (on) Brand.Indigo else MaterialTheme.colorScheme.outline, shape)
                                            .clickable { state.setStructure(s) }.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
                                            HSpace(8.dp)
                                            Text(s.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) Brand.Indigo else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        SectionLabel("主题")
                        var open by remember(sel.id) { mutableStateOf(false) }
                        CollapsibleSummary(
                            text = state.theme.name,
                            open = open, onToggle = { open = !open },
                            leading = { Text("主题", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Themes.all.forEach { t ->
                                    val on = t.id == state.sheet.themeId
                                    val shape = RoundedCornerShape(10.dp)
                                    Box(
                                        Modifier.fillMaxWidth().clip(shape)
                                            .background(if (on) Brand.Indigo.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
                                            .border(1.dp, if (on) Brand.Indigo else MaterialTheme.colorScheme.outline, shape)
                                            .clickable { state.setTheme(t.id) }.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(12.dp).clip(CircleShape).background(parseHex(t.rootFill)))
                                            HSpace(8.dp)
                                            Text(t.name, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) Brand.Indigo else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HSpace(14.dp)

                SectionLabel("标签")
                if (sel.labels.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        sel.labels.forEach { lb ->
                            var lbHover by remember { mutableStateOf(false) }
                            val bg = if (lbHover) Brand.Coral.copy(alpha = 0.14f) else Brand.Indigo.copy(alpha = 0.10f)
                            val fg = if (lbHover) Brand.Coral else Brand.Indigo
                            HoverTip("删除 $lb ×") {
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { state.removeLabel(lb) }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                    val hovered by interaction.collectIsHoveredAsState()
                                    lbHover = hovered
                                    Text("$lb ×", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = fg,
                                        modifier = Modifier.hoverable(interaction))
                                }
                            }
                        }
                    }
                    HSpace(6.dp)
                }
                var labelDraft by remember(sel.id) { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SoftTextField(
                        value = labelDraft,
                        onValueChange = { labelDraft = it },
                        placeholder = "输入标签后回车",
                        singleLine = true,
                        onEnter = { state.addLabel(labelDraft); labelDraft = "" },
                        modifier = Modifier.weight(1f)
                    )
                    HSpace(6.dp)
                    ToolButton("添加", onClick = { state.addLabel(labelDraft); labelDraft = "" })
                }
                HSpace(14.dp)

                SectionLabel("备注")
                SoftTextField(
                    value = sel.note,
                    onValueChange = { v -> state.updateSelected("note") { it.copy(note = v) } },
                    placeholder = "添加备注，支持多行…",
                    singleLine = false,
                    onFocusLost = { state.breakCoalesce() },
                    modifier = Modifier.fillMaxWidth()
                )
                HSpace(10.dp)

                val task = sel.task
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("任务进度")
                    Spacer(Modifier.weight(1f))
                    if (task != null) {
                        Text(
                            if (task.progress >= 100) "已完成" else "${task.progress}%",
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = if (task.progress >= 100) Brand.Teal else Brand.Indigo
                        )
                    }
                    HSpace(6.dp)
                    ToolButton(if (task == null) "启用任务" else "清除任务", onClick = { state.toggleTask() })
                }
                if (task == null) {
                    Text("开启后可滑动设置完成度，并在画布 / 大纲里显示进度。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Slider(
                        value = task.progress.toFloat(),
                        onValueChange = { v -> state.setTaskProgress(v.toInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = Brand.Indigo, activeTrackColor = Brand.Indigo, inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("优先级", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOfTriple().forEach { (p, label) ->
                            val on = task.priority == p
                            val shape = RoundedCornerShape(8.dp)
                            Box(
                                Modifier.clip(shape).background(if (on) Brand.Indigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                                    .border(1.dp, if (on) Brand.Indigo else MaterialTheme.colorScheme.outline, shape)
                                    .clickable { state.setTaskPriority(p) }.padding(horizontal = 8.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) { Text(label, fontSize = 11.sp, color = if (on) Brand.Indigo else MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                }
                HSpace(12.dp)

                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    HoverTip("上移（同级排序）") {
                        ActionSquare("↑", enabled = parent != null && childIdx > 0, modifier = Modifier.weight(1f)) { state.moveSelected(-1) }
                    }
                    HoverTip("下移（同级排序）") {
                        ActionSquare("↓", enabled = parent != null && childIdx >= 0 && childIdx < (parent?.children?.size ?: 0) - 1, modifier = Modifier.weight(1f)) { state.moveSelected(1) }
                    }
                    HoverTip(if (hasBoundary) "移除外框" else "为所选主题添加外框") {
                        ActionSquare(if (hasBoundary) "⊟" else "⊞", enabled = true, modifier = Modifier.weight(1f)) { state.toggleBoundaryOnSelected() }
                    }
                    HoverTip(if (sel.children.isNotEmpty()) "添加概要" else "请先添加子主题") {
                        ActionSquare("∑", enabled = sel.children.isNotEmpty(), modifier = Modifier.weight(1f)) { state.addSummaryOnSelected() }
                    }
                    HoverTip(if (hasBoundary) "移除外框" else "添加外框") {
                        ActionSquare(if (hasBoundary) "▣" else "▢", enabled = true, modifier = Modifier.weight(1f)) { state.toggleBoundaryOnSelected() }
                    }
                    HoverTip("清除样式，恢复主题默认") {
                        ActionSquare("↺", enabled = sel.style != null, modifier = Modifier.weight(1f)) { state.resetStyle() }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSummary(
    text: String,
    open: Boolean,
    onToggle: () -> Unit,
    leading: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .clickable { onToggle() }.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                leading()
                HSpace(6.dp)
                Box(Modifier.size(10.dp).clip(CircleShape).background(Brand.Indigo))
                HSpace(6.dp)
                Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (open) "▾" else "▸", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) {
            HSpace(6.dp)
            content()
        }
    }
}

@Composable
private fun HoverTip(tip: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(modifier.hoverable(interaction)) {
        content()
        if (hovered && tip.isNotEmpty()) {
            androidx.compose.ui.window.Popup(
                popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: androidx.compose.ui.unit.IntRect,
                        windowSize: androidx.compose.ui.unit.IntSize,
                        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                        popupContentSize: androidx.compose.ui.unit.IntSize
                    ): androidx.compose.ui.unit.IntOffset {
                        val x = anchorBounds.center.x - popupContentSize.width / 2
                        val y = anchorBounds.bottom + 6
                        return androidx.compose.ui.unit.IntOffset(x.coerceIn(4, (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4)), y)
                    }
                },
                properties = androidx.compose.ui.window.PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false)
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1B3A))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(tip, fontSize = 11.sp, color = Color.White, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun ActionSquare(glyph: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val fg = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.5f), shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(glyph, fontSize = 13.sp, color = fg) }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, size: Int, onClick: () -> Unit) {
    val shape = CircleShape
    val ring = if (selected) Brand.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    Box(
        Modifier.size(size.dp).clip(shape).background(color)
            .border(if (selected) 3.5.dp else 1.dp, ring, shape)
            .clickable { onClick() }
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    HSpace(8.dp)
}

@Composable
private fun HintRow(label: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(38.dp))
        content()
    }
}

internal fun listOfTriple(): List<Triple<Int, Int, String>> = listOf(
    Triple(0, 0, "低"), Triple(1, 1, "中"), Triple(2, 2, "高")
)
