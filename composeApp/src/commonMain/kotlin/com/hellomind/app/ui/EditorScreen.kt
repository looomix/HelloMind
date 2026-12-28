package com.hellomind.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.ExportKind
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.countAll
import com.hellomind.app.model.countVisible
import com.hellomind.app.model.flattenVisible
import com.hellomind.app.platform.platformName
import com.hellomind.app.state.EditorState
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    state: EditorState,
    onHome: () -> Unit,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onImport: () -> Unit,
    onRename: () -> Unit,
    onExport: (ExportKind) -> Unit
) {
    val layout: MapLayout = remember(state.sheet) { MapLayoutEngine.layout(state.sheet) }
    val q = state.searchQuery.trim()
    val searchMatches: List<String> = remember(state.sheet, q) {
        if (q.isEmpty()) emptyList()
        else state.sheet.root.flattenVisible().map { it.first }
            .filter { it.title.contains(q, ignoreCase = true) || it.note.contains(q, ignoreCase = true) }
            .map { it.id }
    }
    val matchSet: Set<String> = remember(searchMatches) { searchMatches.toSet() }
    val canvasFocus = remember { FocusRequester() }
    val onSearchSubmit: () -> Unit = {
        if (q.isNotEmpty()) {
            if (searchMatches.isEmpty()) state.toast("没有找到包含“$q”的主题")
            else state.beginSearchJump(searchMatches)
        }
    }

    fun handleKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        if (state.editingId != null) return false
        val ctrl = e.isCtrlPressed
        val shift = e.isShiftPressed
        return when {
            ctrl && e.key == Key.Z && shift -> { state.redo(); true }
            ctrl && e.key == Key.Z -> { state.undo(); true }
            ctrl && e.key == Key.Y -> { state.redo(); true }
            ctrl && e.key == Key.S -> { onSave(); true }
            ctrl && e.key == Key.O -> { onOpen(); true }
            ctrl && e.key == Key.N -> { onNew(); true }
            e.key == Key.F2 -> { state.startEdit(); true }
            e.key == Key.Tab -> { state.addChild(); true }
            e.key == Key.Enter && !ctrl -> { state.addSibling(); true }
            e.key == Key.Delete || e.key == Key.Backspace -> { state.deleteSelected(); true }
            e.key == Key.Escape -> { state.select(null); true }
            else -> false
        }
    }

    LaunchedEffect(state.editingId, state.screen) {
        if (state.editingId == null && state.screen == com.hellomind.app.state.Screen.EDITOR) {
            runCatching { canvasFocus.requestFocus() }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val compact = maxWidth < 900.dp
        Column(Modifier.fillMaxSize()) {
            EditorTopBar(
                state = state, compact = compact,
                onHome = onHome, onNew = onNew, onOpen = onOpen, onSave = onSave,
                onImport = onImport, onRename = onRename, onExport = onExport,
                onSearchSubmit = onSearchSubmit
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Row(Modifier.fillMaxSize()) {
                    if (state.showOutline) {
                        OutlinePanel(state)
                        Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)))
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .focusRequester(canvasFocus)
                            .focusable()
                            .onPreviewKeyEvent { e -> handleKey(e) }
                    ) {
                        MindMapCanvas(
                            layout = layout,
                            theme = state.theme,
                            state = state,
                            searchMatches = matchSet,
                            modifier = Modifier.fillMaxSize(),
                            onInteract = { runCatching { canvasFocus.requestFocus() } }
                        )

                        if (!state.showInspector) {
                            Row(
                                Modifier.align(Alignment.BottomStart).padding(14.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ToolButton("＋ 子主题", onClick = { state.addChild() }, accent = Brand.Indigo)
                                ToolButton("＋ 同级", onClick = { state.addSibling() })
                            }
                        }
                    }
                    if (state.showInspector) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)))
                        InspectorPanel(state)
                    }
                }

                // toast
                val toastMsg = state.toast
                if (toastMsg != null) {
                    LaunchedEffect(toastMsg) {
                        delay(2200)
                        if (state.toast == toastMsg) state.toast = null
                    }
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(Brand.Ink.copy(alpha = 0.92f))
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(toastMsg, color = androidx.compose.ui.graphics.Color.White, fontSize = 12.5.sp)
                        }
                    }
                }
            }
            StatusBar(state, searchMatches.size, showHints = !compact && platformName() != "Android")
        }
    }
}

@Composable
private fun EditorTopBar(
    state: EditorState,
    compact: Boolean,
    onHome: () -> Unit,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onImport: () -> Unit,
    onRename: () -> Unit,
    onExport: (ExportKind) -> Unit,
    onSearchSubmit: () -> Unit
) {
    var exportOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { onHome() }.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogoMark(size = 26.dp)
                HSpace(7.dp)
                Wordmark(size = 16.sp)
            }
            HSpace(8.dp)
            VDivider()
            HSpace(8.dp)
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onRename() }.padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    state.sheet.title.ifBlank { "未命名导图" },
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (state.dirty) {
                    HSpace(6.dp)
                    Dot(Brand.Coral, 6.dp)
                }
            }
            HSpace(8.dp)
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SearchBox(state, onSearchSubmit)
                    HSpace(4.dp)
                    ToolButton("撤销", onClick = { state.undo() }, enabled = state.canUndo)
                    ToolButton("重做", onClick = { state.redo() }, enabled = state.canRedo)
                    VDivider()
                    ToolButton("＋ 新建", onClick = onNew)
                    ToolButton("打开", onClick = onOpen)
                    ToolButton("导入", onClick = onImport)
                    ToolButton("保存", onClick = onSave, accent = Brand.Indigo)
                    ToolButton("模板", onClick = { state.showTemplates = true })
                    Box {
                        ToolButton("导出 ▾", onClick = { exportOpen = true })
                        ExportMenu(exportOpen, { exportOpen = false }, onExport)
                    }
                    VDivider()
                    ToolButton("大纲", onClick = { state.showOutline = !state.showOutline }, active = state.showOutline)
                    ToolButton("属性", onClick = { state.showInspector = !state.showInspector }, active = state.showInspector)
                    ToolButton("关于", onClick = { state.showAbout = true })
                    ToolButton("主页", onClick = onHome)
                }
            } else {
                ToolButton("属性", onClick = { state.showInspector = !state.showInspector }, active = state.showInspector)
                HSpace(2.dp)
                ToolButton("主页", onClick = onHome)
            }
        }
        if (compact) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchBox(state, onSearchSubmit)
                HSpace(6.dp)
                ToolButton("撤销", onClick = { state.undo() }, enabled = state.canUndo)
                ToolButton("重做", onClick = { state.redo() }, enabled = state.canRedo)
                HSpace(4.dp)
                ToolButton("＋ 新建", onClick = onNew)
                ToolButton("打开", onClick = onOpen)
                ToolButton("导入", onClick = onImport)
                ToolButton("保存", onClick = onSave, accent = Brand.Indigo)
                Box {
                    ToolButton("导出 ▾", onClick = { exportOpen = true })
                    ExportMenu(exportOpen, { exportOpen = false }, onExport)
                }
                ToolButton("模板", onClick = { state.showTemplates = true })
                ToolButton("大纲", onClick = { state.showOutline = !state.showOutline }, active = state.showOutline)
                ToolButton("关于", onClick = { state.showAbout = true })
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)))
    }
}

@Composable
private fun VDivider() {
    Box(
        Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.8f))
    )
}

@Composable
private fun SearchBox(state: EditorState, onSubmit: () -> Unit) {
    Box(Modifier.width(170.dp)) {
        SoftTextField(
            value = state.searchQuery,
            onValueChange = { state.searchQuery = it },
            placeholder = "搜索主题，回车跳转",
            onEnter = onSubmit,
            modifier = Modifier.fillMaxWidth()
        )
        if (state.searchQuery.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)
                    .clip(CircleShape).clickable { state.searchQuery = "" }.padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text("×", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExportMenu(expanded: Boolean, onDismiss: () -> Unit, onExport: (ExportKind) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        ExportKind.entries.forEach { k ->
            DropdownMenuItem(
                text = { Text("${k.label}  (.${k.ext})", fontSize = 13.sp) },
                onClick = { onDismiss(); onExport(k) }
            )
        }
    }
}

@Composable
private fun StatusBar(state: EditorState, matchCount: Int, showHints: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(28.dp).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${state.sheet.structure.label} · ${state.theme.name}",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HSpace(12.dp)
        Text(
            "主题 ${state.sheet.root.countAll()} · 可见 ${state.sheet.root.countVisible()}",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        val q = state.searchQuery.trim()
        if (q.isNotEmpty()) {
            Text(
                "搜索“$q”命中 $matchCount 处" + if (matchCount > 0) " · 回车逐个跳转" else "",
                fontSize = 11.sp, color = Brand.Indigo
            )
            HSpace(12.dp)
        }
        if (showHints) {
            Text(
                "Tab 子主题 · Enter 同级 · F2 编辑 · Del 删除 · Ctrl+Z 撤销",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
}
