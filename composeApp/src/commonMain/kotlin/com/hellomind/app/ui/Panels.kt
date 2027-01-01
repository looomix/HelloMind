package com.hellomind.app.ui

import com.hellomind.app.i18n.L

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.model.MARKER_GROUPS
import com.hellomind.app.model.QuickStyles
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.flattenVisible
import com.hellomind.app.model.indexOfChild
import com.hellomind.app.model.markerDisplayName
import com.hellomind.app.model.toColor
import com.hellomind.app.model.toHexColor
import com.hellomind.app.platform.openUrl
import com.hellomind.app.platform.platformName
import com.hellomind.app.state.EditorState

private fun Topic.hasExpandedBranch(): Boolean =
    (!collapsed && children.isNotEmpty()) || children.any { it.hasExpandedBranch() }

private val URL_SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

/** Compact but visibly bordered header button; touch builds use a larger minimum hit target. */
@Composable
private fun MiniButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val touch = platformName() == "Android"
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
        hovered -> Brand.Indigo
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
    }
    Box(
        modifier
            .then(if (touch) Modifier.heightIn(min = 40.dp) else Modifier.heightIn(min = 32.dp))
            .clip(RoundedCornerShape(9.dp))
            .background(
                when {
                    !enabled -> Color.Transparent
                    hovered -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
                }
            )
            .border(
                1.dp,
                if (enabled && hovered) Brand.Indigo.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.72f),
                RoundedCornerShape(9.dp)
            )
            .hoverable(interaction, enabled = enabled)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = if (label.length <= 2) 15.sp else 12.sp, fontWeight = FontWeight.SemiBold,
            color = fg, maxLines = 1
        )
    }
}

@Composable
fun OutlinePanel(
    state: EditorState,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onCollapse: (() -> Unit)? = null
) {
    val rows = state.sheet.root.flattenVisible()
    val listState = rememberLazyListState()
    var editingRowId by remember { mutableStateOf<String?>(null) }
    var editingDraft by remember { mutableStateOf("") }
    val anyExpanded = remember(state.sheet.root) { state.sheet.root.children.any { it.hasExpandedBranch() } }
    val canCollapseAll = remember(state.sheet.root) { state.sheet.root.children.any { it.children.isNotEmpty() } }

    // Keep the selected row in view (search jumps, canvas clicks, keyboard focus moves…), but
    // never yank the list while the user is simply browsing it — only scroll when it is off-screen.
    LaunchedEffect(state.selectedId, rows.size) {
        val idx = rows.indexOfFirst { it.first.id == state.selectedId }
        if (idx < 0) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == idx }
        if (!visible) {
            runCatching { listState.animateScrollToItem((idx - 2).coerceAtLeast(0)) }
        }
    }

    Column(
        modifier.fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                L("大纲视图"), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            Text(L("{0} 个", rows.size), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HSpace(4.dp)
            HoverTip(
                when {
                    !canCollapseAll -> L("当前没有可折叠的子分支")
                    anyExpanded -> L("一键折叠所有分支（可撤销）")
                    else -> L("一键展开所有分支（可撤销）")
                }
            ) {
                MiniButton(
                    if (anyExpanded) L("全折") else L("全展"),
                    onClick = { state.setAllCollapsed(anyExpanded) },
                    enabled = canCollapseAll
                )
            }
            if (onClose != null) {
                HSpace(4.dp)
                HoverTip(L("关闭大纲面板")) {
                    MiniButton("✕", onClick = onClose)
                }
            }
            if (onCollapse != null) {
                HSpace(4.dp)
                HoverTip(L("收起大纲视图（Alt+1）")) {
                    MiniButton("‹", onClick = onCollapse)
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (state.sheet.root.children.isEmpty()) {
                item {
                    Box(
                        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            L("还没有子主题\n按 Tab 或点击画布下方“＋ 子主题”开始"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            items(rows, key = { it.first.id }) { pair ->
                val (topic, depth) = pair
                val selected = topic.id == state.selectedId
                val padStart = (minOf(depth, 12) * 10).dp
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
                        Modifier.fillMaxWidth().padding(start = padStart, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SoftTextField(
                            value = editingDraft,
                            onValueChange = { editingDraft = it },
                            placeholder = L("Enter 完成 / Esc 取消"),
                            requestFocusOnAppear = true,
                            selectAllOnFocus = true,
                            onEnter = {
                                state.renameTopic(topic.id, editingDraft)
                                editingRowId = null
                            },
                            onEscape = { editingRowId = null },
                            onFocusLost = {
                                if (editingRowId == topic.id) {
                                    state.renameTopic(topic.id, editingDraft)
                                    editingRowId = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 34.dp
                        )
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(start = padStart, bottom = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .pointerInput(topic.id, state.selectedId) {
                                detectTapGestures(
                                    onTap = {
                                        val editing = editingRowId
                                        if (editing != null && editing != topic.id) {
                                            state.renameTopic(editing, editingDraft)
                                            editingRowId = null
                                        }
                                        state.select(topic.id)
                                        state.focusId = topic.id
                                        state.focusToken++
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
                            .padding(vertical = 7.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.width(3.dp).height(22.dp).clip(CircleShape)
                                .background(if (selected) Brand.Indigo else Color.Transparent)
                        )
                        HSpace(4.dp)
                        if (topic.children.isNotEmpty()) {
                            val touch = platformName() == "Android"
                            HoverTip(if (topic.collapsed) L("展开分支") else L("折叠分支")) {
                                Box(
                                    Modifier
                                        .size(if (touch) 40.dp else 30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { state.toggleCollapse(topic.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (topic.collapsed) "▶" else "▼",
                                        fontSize = if (touch) 12.sp else 10.sp,
                                        color = if (selected) Brand.Indigo else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HSpace(2.dp)
                        } else {
                            Spacer(Modifier.width(32.dp))
                        }
                        HoverTip(
                            topic.title.ifBlank { L("未命名") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                topic.title.ifBlank { L("未命名") },
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(
    title: String,
    onClose: (() -> Unit)?,
    onCollapse: (() -> Unit)?,
    collapseTip: String
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
        )
        if (onClose != null) {
            HoverTip(L("关闭面板")) {
                MiniButton("✕", onClick = onClose)
            }
        }
        if (onCollapse != null) {
            HSpace(4.dp)
            HoverTip(collapseTip) {
                MiniButton("›", onClick = onCollapse)
            }
        }
    }
}

@Composable
private fun CollapsibleSummary(
    label: String,
    value: String,
    open: Boolean,
    onToggle: () -> Unit,
    dots: List<Color> = emptyList()
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable { onToggle() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HSpace(8.dp)
        if (dots.isNotEmpty()) {
            Box(
                Modifier.size(14.dp).clip(CircleShape)
                    .background(Brush.linearGradient(dots))
            )
            HSpace(6.dp)
        }
        Text(
            value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        HSpace(6.dp)
        Text(
            if (open) "▾" else "▸", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun InspectorPanel(
    state: EditorState,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onCollapse: (() -> Unit)? = null
) {
    val theme = state.theme
    val sel: Topic? = state.selected
    val scroll = rememberScrollState()
    var structureOpen by remember { mutableStateOf(false) }
    var themeOpen by remember { mutableStateOf(false) }
    var activeMarkerGroup by remember { mutableStateOf(MARKER_GROUPS.first().id) }

    // Selecting another topic should bring the editor fields back into view, but never yank the
    // panel while the user is typing in a note / link field.
    LaunchedEffect(state.selectedId) {
        if (state.inputFocusCount == 0) runCatching { scroll.animateScrollTo(0) }
    }
    // Leaving the panel ends any open text coalescing session so a later edit starts a fresh undo step.
    DisposableEffect(Unit) { onDispose { state.breakCoalesce() } }

    Column(
        modifier.fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp)
    ) {
        PanelHeader(L("属性面板"), onClose, onCollapse, L("收起属性面板（Alt+2）"))

        // ---------------- selected node first (the most frequent reason to open this panel) ----------------
        SectionLabel(L("所选主题"))
        if (sel == null) {
            Column(
                Modifier.fillMaxWidth().padding(top = 18.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(L("未选择主题"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                VSpace(8.dp)
                Text(
                    L("点击画布或大纲中的主题后，可在这里编辑文字、颜色、标记、标签、备注、链接和任务。"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 19.sp
                )
            }
        } else {
            val depth = state.depthOf(sel.id)
            val curSize = sel.style?.fontSize ?: when (depth) { 0 -> 22; 1 -> 17; else -> 15 }
            val curBold = sel.style?.bold ?: (depth <= 1)

            SoftTextField(
                value = sel.title,
                onValueChange = { v -> state.updateSelected("title") { it.copy(title = v) } },
                placeholder = L("主题文字"),
                modifier = Modifier.fillMaxWidth(),
                onFocusLost = { state.finishTitleSession() }
            )
            VSpace(8.dp)

            Text(L("快速样式"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickStyles.all.forEach { preset ->
                    SelectChip(
                        text = L(preset.nameKey),
                        selected = false,
                        onClick = { state.applyQuickStyle(preset.id) }
                    )
                }
            }
            VSpace(8.dp)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("字号"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HSpace(8.dp)
                ToolButton("−", onClick = { state.setFontSize((curSize - 1).coerceIn(11, 44)) })
                Text("$curSize", fontSize = 13.sp, modifier = Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurface)
                ToolButton("＋", onClick = { state.setFontSize((curSize + 1).coerceIn(11, 44)) })
                HSpace(8.dp)
                SelectChip(L("B 加粗"), selected = curBold, onClick = { state.toggleBold() })
                HSpace(6.dp)
                ToolButton(L("默认"), onClick = { state.resetFontStyle() })
            }
            VSpace(8.dp)

            Text(L("文字颜色"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SwatchRow(
                colors = listOf(0xFFFFFFFF, 0xFF1E1B3A, 0xFF5B4BE8, 0xFF8B5CF6, 0xFFFF7A59, 0xFF14B8A6, 0xFFF59E0B, 0xFFE11D48),
                current = sel.style?.textColor?.let { com.hellomind.app.model.parseHexColor(it) },
                onPick = { state.setTextColor(it?.toHexColor()) },
                allowDefault = true
            )
            VSpace(8.dp)

            Text(L("填充颜色"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SwatchRow(
                colors = theme.branchColors.take(6) + listOf(0xFFFFFFFF, 0xFF1E1B3A),
                current = sel.style?.fill?.let { com.hellomind.app.model.parseHexColor(it) },
                onPick = { state.setFill(it?.toHexColor()) },
                allowDefault = true
            )
            VSpace(8.dp)

            Text(L("标记"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MARKER_GROUPS.forEach { group ->
                    SelectChip(
                        text = L(group.nameKey),
                        selected = activeMarkerGroup == group.id,
                        onClick = { activeMarkerGroup = group.id }
                    )
                }
            }
            VSpace(6.dp)
            MARKER_GROUPS.firstOrNull { it.id == activeMarkerGroup }?.let { group ->
                group.markers.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { emoji ->
                            HoverTip(markerDisplayName(emoji), Modifier.weight(1f)) {
                                SelectChip(
                                    emoji, selected = emoji in sel.markers,
                                    onClick = { state.toggleMarker(emoji) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    VSpace(6.dp)
                }
            }

            Text(L("标签"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            if (sel.labels.isNotEmpty()) {
                sel.labels.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { lb ->
                            val interaction = remember(lb) { MutableInteractionSource() }
                            val hovered by interaction.collectIsHoveredAsState()
                            val fg = if (hovered) MaterialTheme.colorScheme.error else Brand.Indigo
                            HoverTip(L("删除标签“{0}”（删除后可在提示条撤销）", lb)) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(9.dp))
                                        .background(fg.copy(alpha = if (hovered) 0.18f else 0.12f))
                                        .hoverable(interaction)
                                        .clickable { state.removeLabel(lb) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        if (hovered) L("删除 {0} ×", lb) else "$lb  ×",
                                        fontSize = 11.sp, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    VSpace(4.dp)
                }
                VSpace(2.dp)
            }
            LabelAdder(state)

            VSpace(8.dp)
            Text(L("备注"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SoftTextField(
                value = sel.note,
                onValueChange = { v -> state.updateSelected("note") { it.copy(note = v) } },
                placeholder = L("为这个主题补充说明…"),
                singleLine = false,
                minHeight = 68.dp,
                modifier = Modifier.fillMaxWidth(),
                onFocusLost = { state.breakCoalesce() }
            )
            VSpace(8.dp)

            Text(L("超链接"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                SoftTextField(
                    value = sel.hyperlink,
                    onValueChange = { v -> state.updateSelected("link") { it.copy(hyperlink = v) } },
                    placeholder = "https://example.com",
                    modifier = Modifier.weight(1f),
                    onFocusLost = { state.breakCoalesce() }
                )
                HSpace(6.dp)
                ToolButton(
                    L("打开"),
                    enabled = sel.hyperlink.isNotBlank(),
                    onClick = {
                        val raw = sel.hyperlink.trim()
                        val url = if (URL_SCHEME.containsMatchIn(raw)) raw else "https://$raw"
                        if (!openUrl(url)) state.toast(L("无法打开链接，请检查地址或系统浏览器"))
                    }
                )
            }
            VSpace(8.dp)

            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectChip(L("任务"), selected = sel.task != null, onClick = { state.toggleTask() })
                HSpace(8.dp)
                Text(
                    sel.task?.let { L("进度 {0}%", it.progress) } ?: L("未启用任务进度"),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sel.task?.let { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HoverTip(L("减少 10%")) {
                        ToolButton("−", onClick = { state.setTaskProgress(task.progress - 10) })
                    }
                    Slider(
                        value = task.progress / 100f,
                        onValueChange = { v -> state.setTaskProgress((v * 100).toInt()) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                    HoverTip(L("增加 10%")) {
                        ToolButton("＋", onClick = { state.setTaskProgress(task.progress + 10) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(L("无"), L("低"), L("中"), L("高")).forEachIndexed { i, label ->
                        SelectChip(label, selected = task.priority == i, onClick = { state.setTaskPriority(i) }, modifier = Modifier.weight(1f))
                    }
                }
            }
            VSpace(10.dp)

            // Compact single-row actions; boundary-aware move buttons disable at the ends.
            val parent = remember(state.sheet, sel.id, sel.children) { state.sheet.root.findParentOf(sel.id) }
            val idx = if (parent != null) parent.indexOfChild(sel.id) else -1
            val canUp = parent != null && idx > 0
            val canDown = parent != null && idx >= 0 && idx < parent.children.size - 1
            val hasBoundary = state.sheet.boundaries.any { sel.id in it.topics }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HoverTip(
                    when {
                        parent == null -> L("中心主题不能移动")
                        canUp -> L("上移主题")
                        else -> L("已经是第一项")
                    },
                    Modifier.weight(1f)
                ) {
                    ToolButton("↑", onClick = { state.moveSelected(-1) }, enabled = canUp, modifier = Modifier.fillMaxWidth())
                }
                HoverTip(
                    when {
                        parent == null -> L("中心主题不能移动")
                        canDown -> L("下移主题")
                        else -> L("已经是最后一项")
                    },
                    Modifier.weight(1f)
                ) {
                    ToolButton("↓", onClick = { state.moveSelected(1) }, enabled = canDown, modifier = Modifier.fillMaxWidth())
                }
                if (sel.children.isNotEmpty()) {
                    HoverTip(if (sel.collapsed) L("展开分支") else L("折叠分支"), Modifier.weight(1f)) {
                        ToolButton(
                            if (sel.collapsed) "⊞" else "⊟",
                            onClick = { state.toggleCollapse() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HoverTip(L("概括子主题"), Modifier.weight(1f)) {
                        ToolButton("∑", onClick = { state.addSummaryOnSelected() }, modifier = Modifier.fillMaxWidth())
                    }
                }
                HoverTip(if (hasBoundary) L("移除外框") else L("外框包裹"), Modifier.weight(1f)) {
                    ToolButton(
                        if (hasBoundary) "▣" else "▢",
                        onClick = { state.toggleBoundaryOnSelected() },
                        active = hasBoundary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                HoverTip(L("恢复默认样式"), Modifier.weight(1f)) {
                    ToolButton("↺", onClick = { state.resetStyle() }, modifier = Modifier.fillMaxWidth())
                }
            }
            VSpace(4.dp)
        }

        // ---------------- structure (collapsed into a one-line summary by default) ----------------
        VSpace(10.dp)
        CollapsibleSummary(
            label = L("结构"), value = state.sheet.structure.label,
            open = structureOpen, onToggle = { structureOpen = !structureOpen }
        )
        if (structureOpen) {
            VSpace(6.dp)
            StructureType.entries.toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s ->
                        SelectChip(
                            s.label, selected = state.sheet.structure == s,
                            onClick = { state.setStructure(s) }, modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                VSpace(6.dp)
            }
        }

        // ---------------- theme ----------------
        VSpace(10.dp)
        CollapsibleSummary(
            label = L("主题"), value = L(theme.name),
            open = themeOpen, onToggle = { themeOpen = !themeOpen },
            dots = listOf(theme.rootFillA.toColor(), theme.rootFillB.toColor())
        )
        if (themeOpen) {
            VSpace(6.dp)
            Themes.all.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t ->
                        val active = state.sheet.themeId == t.id
                        Row(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(
                                    if (active) 1.5.dp else 1.dp,
                                    if (active) Brand.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { state.setTheme(t.id) }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(18.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(t.rootFillA.toColor(), t.rootFillB.toColor())))
                            )
                            HSpace(7.dp)
                            Text(
                                L(t.name), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                VSpace(6.dp)
            }
        }
        VSpace(24.dp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwatchRow(
    colors: List<Long>,
    current: Long?,
    onPick: (Long?) -> Unit,
    allowDefault: Boolean = false
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        colors.forEach { c ->
            val active = current != null && (current and 0xFFFFFFL) == (c and 0xFFFFFFL)
            // 36dp touch target around a 24dp visual swatch.
            HoverTip(if (active) L("当前颜色") else L("选择颜色")) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).clickable { onPick(c) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape)
                            .background(c.toColor())
                            .border(
                                if (active) 3.5.dp else 1.dp,
                                if (active) Brand.Indigo else MaterialTheme.colorScheme.outline,
                                CircleShape
                            )
                    )
                }
            }
        }
        if (allowDefault) {
            Box(
                Modifier.padding(start = 2.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .clickable { onPick(null) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(L("默认"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LabelAdder(state: EditorState) {
    var draft by remember(state.selectedId) { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SoftTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = L("输入标签后回车"),
            onEnter = {
                if (draft.isNotBlank() && state.addLabel(draft)) draft = ""
            },
            modifier = Modifier.weight(1f)
        )
        HSpace(6.dp)
        ToolButton(L("添加"), onClick = {
            if (draft.isNotBlank() && state.addLabel(draft)) draft = ""
        })
    }
}
