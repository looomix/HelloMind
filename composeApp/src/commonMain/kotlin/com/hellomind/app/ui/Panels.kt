package com.hellomind.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.model.MARKER_PALETTE
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.flattenVisible
import com.hellomind.app.model.toColor
import com.hellomind.app.model.toHexColor
import com.hellomind.app.state.EditorState

@Composable
fun OutlinePanel(state: EditorState, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val rows = state.sheet.root.flattenVisible()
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
                "大纲视图", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            Text("${rows.size} 个主题", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onClose != null) {
                HSpace(6.dp)
                ToolButton("关闭", onClick = onClose)
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(rows, key = { it.first.id }) { pair ->
                val (topic, depth) = pair
                val selected = topic.id == state.selectedId
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = (depth * 14).dp, bottom = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable {
                            state.select(topic.id)
                            state.focusId = topic.id
                            state.focusToken++
                        }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (topic.children.isNotEmpty()) {
                        Text(
                            if (topic.collapsed) "▶" else "▼",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(16.dp)
                        )
                    } else {
                        Spacer(Modifier.width(16.dp))
                    }
                    Text(
                        topic.title.ifBlank { "未命名" },
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun InspectorPanel(state: EditorState, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val theme = state.theme
    val sel: Topic? = state.selected
    Column(
        modifier.fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "属性面板", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            if (onClose != null) ToolButton("关闭", onClick = onClose)
        }

        // ---------------- structure ----------------
        SectionLabel("结构")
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

        // ---------------- theme ----------------
        SectionLabel("主题")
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
                            t.name, fontSize = 12.sp, maxLines = 1,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            VSpace(6.dp)
        }

        // ---------------- node ----------------
        SectionLabel("所选主题")
        if (sel == null) {
            Text(
                "点击画布中的任意主题，即可在这里编辑它的文字、颜色、标记、标签、备注和任务。",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp
            )
        } else {
            val depth = state.depthOf(sel.id)
            val curSize = sel.style?.fontSize ?: when (depth) { 0 -> 22; 1 -> 17; else -> 15 }
            val curBold = sel.style?.bold ?: (depth <= 1)

            SoftTextField(
                value = sel.title,
                onValueChange = { v -> state.updateSelected("title") { it.copy(title = v) } },
                placeholder = "主题文字",
                modifier = Modifier.fillMaxWidth(),
                onFocusLost = { state.finishTitleSession() }
            )
            VSpace(8.dp)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("字号", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HSpace(8.dp)
                ToolButton("−", onClick = { state.setFontSize((curSize - 1).coerceIn(11, 44)) })
                Text("$curSize", fontSize = 13.sp, modifier = Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurface)
                ToolButton("＋", onClick = { state.setFontSize((curSize + 1).coerceIn(11, 44)) })
                HSpace(8.dp)
                SelectChip("B 加粗", selected = curBold, onClick = { state.toggleBold() })
                HSpace(6.dp)
                ToolButton("默认", onClick = { state.resetFontStyle() })
            }
            VSpace(8.dp)

            Text("文字颜色", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SwatchRow(
                colors = listOf(0xFFFFFFFF, 0xFF1E1B3A, 0xFF5B4BE8, 0xFF8B5CF6, 0xFFFF7A59, 0xFF14B8A6, 0xFFF59E0B, 0xFFE11D48),
                current = sel.style?.textColor?.let { com.hellomind.app.model.parseHexColor(it) },
                onPick = { state.setTextColor(it?.toHexColor()) },
                allowDefault = true
            )
            VSpace(8.dp)

            Text("填充颜色", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SwatchRow(
                colors = theme.branchColors.take(6) + listOf(0xFFFFFFFF, 0xFF1E1B3A),
                current = sel.style?.fill?.let { com.hellomind.app.model.parseHexColor(it) },
                onPick = { state.setFill(it?.toHexColor()) },
                allowDefault = true
            )
            VSpace(8.dp)

            Text("标记", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            MARKER_PALETTE.chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (emoji, name) ->
                        SelectChip(
                            emoji, selected = emoji in sel.markers,
                            onClick = { state.toggleMarker(emoji) }, modifier = Modifier.weight(1f)
                        )
                    }
                }
                VSpace(6.dp)
            }

            Text("标签", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            if (sel.labels.isNotEmpty()) {
                sel.labels.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { lb ->
                            Box(
                                Modifier.clip(RoundedCornerShape(9.dp))
                                    .background(Brand.Indigo.copy(alpha = 0.12f))
                                    .clickable { state.removeLabel(lb) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("$lb  ×", fontSize = 11.sp, color = Brand.Indigo, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    VSpace(4.dp)
                }
                VSpace(2.dp)
            }
            LabelAdder(state)

            VSpace(8.dp)
            Text("备注", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SoftTextField(
                value = sel.note,
                onValueChange = { v -> state.updateSelected("note") { it.copy(note = v) } },
                placeholder = "为这个主题补充说明…",
                singleLine = false,
                minHeight = 68.dp,
                modifier = Modifier.fillMaxWidth(),
                onFocusLost = { state.breakCoalesce() }
            )
            VSpace(8.dp)

            Text("超链接", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(4.dp)
            SoftTextField(
                value = sel.hyperlink,
                onValueChange = { v -> state.updateSelected("link") { it.copy(hyperlink = v) } },
                placeholder = "https://example.com",
                modifier = Modifier.fillMaxWidth(),
                onFocusLost = { state.breakCoalesce() }
            )
            VSpace(8.dp)

            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectChip("任务", selected = sel.task != null, onClick = { state.toggleTask() })
                HSpace(8.dp)
                Text(
                    if (sel.task == null) "未启用任务进度" else "进度 ${sel.task!!.progress}%",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            sel.task?.let { task ->
                Slider(
                    value = task.progress / 100f,
                    onValueChange = { v -> state.setTaskProgress((v * 100).toInt()) },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("无", "低", "中", "高").forEachIndexed { i, label ->
                        SelectChip(label, selected = task.priority == i, onClick = { state.setTaskPriority(i) }, modifier = Modifier.weight(1f))
                    }
                }
            }
            VSpace(8.dp)

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton("↑ 上移", onClick = { state.moveSelected(-1) })
                ToolButton("↓ 下移", onClick = { state.moveSelected(1) })
                if (sel.children.isNotEmpty()) {
                    ToolButton(if (sel.collapsed) "展开分支" else "折叠分支", onClick = { state.toggleCollapse() })
                }
            }
            VSpace(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(
                    if (state.sheet.boundaries.any { sel.id in it.topics }) "移除外框" else "外框包裹",
                    onClick = { state.toggleBoundaryOnSelected() }
                )
                if (sel.children.isNotEmpty()) ToolButton("概括子主题", onClick = { state.addSummaryOnSelected() })
                ToolButton("恢复默认样式", onClick = { state.resetStyle() })
            }
        }
        VSpace(24.dp)
    }
}

@Composable
private fun SwatchRow(
    colors: List<Long>,
    current: Long?,
    onPick: (Long?) -> Unit,
    allowDefault: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.forEach { c ->
            val active = current != null && (current and 0xFFFFFFL) == (c and 0xFFFFFFL)
            // 36dp touch target around a 24dp visual swatch.
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable { onPick(c) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape)
                        .background(c.toColor())
                        .border(
                            if (active) 2.5.dp else 1.dp,
                            if (active) Brand.Indigo else MaterialTheme.colorScheme.outline,
                            CircleShape
                        )
                )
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
                Text("默认", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            placeholder = "输入标签后回车",
            onEnter = {
                if (draft.isNotBlank()) {
                    state.addLabel(draft)
                    draft = ""
                }
            },
            modifier = Modifier.weight(1f)
        )
        HSpace(6.dp)
        ToolButton("添加", onClick = {
            if (draft.isNotBlank()) {
                state.addLabel(draft)
                draft = ""
            }
        })
    }
}
