package com.hellomind.app.ui

import com.hellomind.app.i18n.L

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.ExportKind
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.countAll
import com.hellomind.app.model.countVisible
import com.hellomind.app.model.filterVisible
import com.hellomind.app.platform.formatClock
import com.hellomind.app.platform.platformName
import com.hellomind.app.state.EditorState

private val OutlineDefaultWidth = EditorState.DEFAULT_OUTLINE_DP.dp
private val InspectorDefaultWidth = EditorState.DEFAULT_INSPECTOR_DP.dp
private val PanelMinWidth = EditorState.MIN_PANEL_DP.dp
private val PanelMaxWidth = EditorState.MAX_PANEL_DP.dp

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
        else state.sheet.root.filterVisible { it.title.contains(q, ignoreCase = true) || it.note.contains(q, ignoreCase = true) }
    }
    val matchSet: Set<String> = remember(searchMatches) { searchMatches.toHashSet() }
    val matchIndex: Int = if (q.isEmpty()) -1 else searchMatches.indexOf(state.selectedId)
    val onSearchStep: (Boolean) -> Unit = { forward: Boolean ->
        if (q.isNotEmpty()) {
            if (searchMatches.isEmpty()) state.toast(L("没有找到包含“{0}”的主题", q))
            else state.beginSearchJump(searchMatches, forward)
        }
    }
    LaunchedEffect(state.searchStepToken) {
        if (state.searchStepToken > 0) onSearchStep(state.searchStepForward)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val compact = maxWidth < 1240.dp
        val phone = maxWidth < 640.dp
        val singlePanel = maxWidth < 1100.dp

        // Keep the state's layout flag in sync so shortcuts (Alt+1/2, F9) follow the same rules.
        // On narrow windows keep at least one side panel closed so the canvas always has room;
        // remember what we auto-collapsed so widening the window again restores the inspector.
        LaunchedEffect(singlePanel) {
            state.narrowWindow = singlePanel
            if (singlePanel) {
                if (state.showOutline && state.showInspector) {
                    state.showInspector = false
                    state.autoClosedInspector = true
                    state.focusModeRestore = null
                    state.persistPrefs()
                    state.toast(
                        L("窗口较窄，已自动收起属性面板"),
                        actionLabel = L("恢复"),
                        action = { state.restoreAutoClosedInspector() }
                    )
                }
            } else if (state.autoClosedInspector) {
                state.autoClosedInspector = false
                if (!state.showInspector) {
                    state.showInspector = true
                    state.persistPrefs()
                }
            }
        }

        Column(Modifier.fillMaxSize()) {
            EditorTopBar(
                state = state, compact = compact,
                matchCount = searchMatches.size, matchIndex = matchIndex,
                onHome = onHome, onNew = onNew, onOpen = onOpen, onSave = onSave,
                onImport = onImport, onRename = onRename, onExport = onExport,
                onSearchStep = onSearchStep
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (phone) {
                    // Phone layout: canvas is always full width; panels slide over it as overlays.
                    Box(Modifier.fillMaxSize()) {
                        MindMapCanvas(
                            layout = layout,
                            theme = state.theme,
                            state = state,
                            searchMatches = matchSet,
                            modifier = Modifier.fillMaxSize()
                        )
                        val quickAlpha by animateFloatAsState(
                            targetValue = if (state.canvasIdle) 0.62f else 1f,
                            animationSpec = tween(320), label = "quickAlpha"
                        )
                        if (!state.showInspector) {
                            QuickAddBar(
                                state,
                                Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 64.dp)
                                    .graphicsLayer { alpha = quickAlpha }
                            )
                        }
                        if (state.showOutline) {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                                OutlinePanel(state, Modifier.fillMaxSize(), onClose = { state.hideOutlinePanel() })
                            }
                        }
                        if (state.showInspector) {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                                InspectorPanel(state, Modifier.fillMaxSize(), onClose = { state.hideInspectorPanel() })
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        val outlineTarget = if (state.showOutline) state.outlineWidthDp.dp else 0.dp
                        val outlineAnim by animateDpAsState(
                            targetValue = outlineTarget.coerceIn(0.dp, PanelMaxWidth),
                            animationSpec = tween(190), label = "outlineW"
                        )
                        if (outlineAnim > 0.dp) {
                            Box(Modifier.width(outlineAnim).fillMaxHeight().clipToBounds()) {
                                OutlinePanel(
                                    state,
                                    Modifier.width(state.outlineWidthDp.coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP).dp).fillMaxHeight(),
                                    onCollapse = { state.hideOutlinePanel() }
                                )
                            }
                            PanelSplitter(leftSide = true, state = state)
                        }
                                                Box(Modifier.weight(1f).fillMaxHeight()) {
                            MindMapCanvas(
                                layout = layout,
                                theme = state.theme,
                                state = state,
                                searchMatches = matchSet,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (!state.showOutline && outlineAnim < 0.5.dp) {
                                CollapsedPanelHandle(
                                    glyph = "›", tip = L("展开大纲视图（Alt+1）"),
                                    modifier = Modifier.align(Alignment.CenterStart),
                                    onClick = { state.showOutlinePanel() }
                                )
                            }
                            val quickAlpha by animateFloatAsState(
                                targetValue = if (state.canvasIdle) 0.62f else 1f,
                                animationSpec = tween(320), label = "quickAlpha"
                            )
                            if (!state.showInspector) {
                                QuickAddBar(
                                    state,
                                    Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 64.dp)
                                        .graphicsLayer { alpha = quickAlpha }
                                )
                            }
                            if (!state.showInspector) {
                                // Right-edge handle lives over the canvas edge when the inspector is hidden.
                                CollapsedPanelHandle(
                                    glyph = "‹", tip = L("展开属性面板（Alt+2）"),
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                    onClick = { state.showInspectorPanel() }
                                )
                            }
                        }
                        val inspectorTarget = if (state.showInspector) state.inspectorWidthDp.dp else 0.dp
                        val inspectorAnim by animateDpAsState(
                            targetValue = inspectorTarget.coerceIn(0.dp, PanelMaxWidth),
                            animationSpec = tween(190), label = "inspectorW"
                        )
                        if (inspectorAnim > 0.dp) {
                            PanelSplitter(leftSide = false, state = state)
                            Box(Modifier.width(inspectorAnim).fillMaxHeight().clipToBounds()) {
                                InspectorPanel(
                                    state,
                                    Modifier.width(state.inspectorWidthDp.coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP).dp).fillMaxHeight(),
                                    onCollapse = { state.hideInspectorPanel() }
                                )
                            }
                        }
                    }
                }
                if (state.focusModeRestore != null) {
                    FocusExitChip(state, Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
                }
            }
            StatusBar(state, searchMatches.size, showHints = !compact && platformName() != "Android")
        }
    }
}

@Composable
private fun CollapsedPanelHandle(
    glyph: String,
    tip: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val touch = platformName() == "Android"
    HoverTip(tip, modifier.padding(horizontal = 3.dp)) {
        Box(
            Modifier
                .width(if (touch) 44.dp else 34.dp)
                .height(if (touch) 84.dp else 72.dp)
                .clip(shape)
                .background(
                    if (hovered) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
                )
                .border(
                    if (hovered) 1.5.dp else 1.dp,
                    if (hovered) Brand.Indigo.copy(alpha = 0.9f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.95f),
                    shape
                )
                .hoverable(interaction)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                glyph, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = if (hovered) Brand.Indigo else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun FocusExitChip(state: EditorState, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val alpha by animateFloatAsState(
        targetValue = if (state.canvasIdle && !hovered) 0.42f else 0.96f,
        animationSpec = tween(260),
        label = "focusChipAlpha"
    )
    HoverTip(L("退出专注模式（F9 / Esc）"), modifier.graphicsLayer { this.alpha = alpha }) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f), RoundedCornerShape(50))
                .hoverable(interaction)
                .clickable { state.exitFocusModeIfActive() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                L("专注模式中 · 点击或按 F9/Esc 退出"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Draggable divider between a side panel and the canvas; double-click restores the default width. */
@Composable
private fun PanelSplitter(leftSide: Boolean, state: EditorState) {
    val density = LocalDensity.current.density
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tip = L("拖动调整宽度，双击恢复默认宽度")
    HoverTip(tip) {
        Box(
            Modifier
                .width(10.dp)
                .fillMaxHeight()
                .hoverable(interaction)
                .pointerInput(leftSide) {
                    val d = density
                    detectDragGestures(
                        onDragEnd = { state.persistPrefs() },
                        onDragCancel = { state.persistPrefs() }
                    ) { change, drag ->
                        change.consume()
                        val delta = drag.x / d
                        if (leftSide) {
                            state.outlineWidthDp = (state.outlineWidthDp + delta)
                                .coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP)
                        } else {
                            state.inspectorWidthDp = (state.inspectorWidthDp - delta)
                                .coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP)
                        }
                    }
                }
                .pointerInput(leftSide) {
                    detectTapGestures(onDoubleTap = {
                        if (leftSide) state.outlineWidthDp = EditorState.DEFAULT_OUTLINE_DP
                        else state.inspectorWidthDp = EditorState.DEFAULT_INSPECTOR_DP
                        state.persistPrefs()
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .width(if (hovered) 3.dp else 1.dp)
                    .fillMaxHeight()
                    .background(
                        if (hovered) Brand.Indigo.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    )
            )
            if (hovered) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Brand.Indigo)
                        .padding(horizontal = 1.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⋮",
                        fontSize = 12.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAddBar(state: EditorState, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HoverTip(L("为所选主题添加子主题（Tab）")) {
            ToolButton(L("＋ 子主题"), onClick = { state.addChild() }, accent = Brand.Indigo)
        }
        HoverTip(L("为所选主题添加同级主题（Enter）")) {
            ToolButton(L("＋ 同级"), onClick = { state.addSibling() })
        }
        if (!state.showInspector) {
            HoverTip(L("展开属性面板（Alt+2）")) {
                ToolButton(L("属性"), onClick = { state.showInspectorPanel() })
            }
        }
    }
}

@Composable
private fun EditorTopBar(
    state: EditorState,
    compact: Boolean,
    matchCount: Int,
    matchIndex: Int,
    onHome: () -> Unit,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onImport: () -> Unit,
    onRename: () -> Unit,
    onExport: (ExportKind) -> Unit,
    onSearchStep: (Boolean) -> Unit
) {
    var exportOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val savedTime = state.savedAt?.let { formatClock(it) }
    val dark = state.effectiveDarkChrome()
    val titleTip = buildString {
        append(L("点击重命名 · Ctrl+S 保存为 "))
        append(state.saveTargetName())
    }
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
            HoverTip(titleTip, Modifier.weight(1f)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onRename() }.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        state.sheet.title.ifBlank { L("未命名导图") },
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    HSpace(8.dp)
                    // Save-status pill: amber while there are unsaved edits, calm green once saved.
                    val saved = state.savedToFile
                    val pillBg = if (saved) Brand.Teal.copy(alpha = 0.14f) else Brand.Coral.copy(alpha = 0.14f)
                    val pillFg = if (saved) Brand.Teal else Brand.Coral
                    val pillText = when {
                        !saved -> L("● 未保存")
                        savedTime != null -> L("已保存 {0}", savedTime)
                        else -> L("已保存")
                    }
                    HoverTip(if (!saved) L("点击立即保存（Ctrl+S）") else L("所有修改已保存")) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .clickable(enabled = !saved) { onSave() }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(pillText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = pillFg, maxLines = 1)
                        }
                    }
                }
            }
            HSpace(8.dp)
            if (!compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SearchBox(state, matchCount, matchIndex, width = 220.dp, onStep = onSearchStep)
                    HSpace(6.dp)
                    ToolGroup {
                        HoverTip(L("撤销（Ctrl+Z）")) {
                            ToolButton(L("撤销"), icon = "↶", onClick = { state.undo() }, enabled = state.canUndo)
                        }
                        HoverTip(L("重做（Ctrl+Y / Ctrl+Shift+Z）")) {
                            ToolButton(L("重做"), icon = "↷", onClick = { state.redo() }, enabled = state.canRedo)
                        }
                    }
                    HSpace(4.dp)
                    ToolGroup {
                        HoverTip(L("保存当前导图（Ctrl+S）")) {
                            ToolButton(L("保存"), icon = "✓", onClick = onSave, accent = Brand.Indigo, filled = true)
                        }
                        HoverTip(L("打开模板中心")) {
                            ToolButton(L("模板"), icon = "▦", onClick = { state.showTemplates = true })
                        }
                        Box {
                            HoverTip(L("导出为图片 / 文档 / Xmind（Ctrl+Shift+E 重复上次格式）")) {
                                ToolButton(L("导出"), icon = "↗", onClick = { exportOpen = true })
                            }
                            ExportMenu(exportOpen, { exportOpen = false }, onExport, state.lastExportExt)
                        }
                    }
                    HSpace(4.dp)
                    ToolGroup {
                        HoverTip(if (state.showOutline) L("点击收起大纲视图（Alt+1）") else L("点击展开大纲视图（Alt+1）")) {
                            ToolButton(L("大纲"), icon = "☰", onClick = { state.toggleOutlinePanel() }, active = state.showOutline)
                        }
                        HoverTip(if (state.showInspector) L("点击收起属性面板（Alt+2）") else L("点击展开属性面板（Alt+2）")) {
                            ToolButton(L("属性"), icon = "⚙", onClick = { state.toggleInspectorPanel() }, active = state.showInspector)
                        }
                    }
                    HSpace(4.dp)
                    ToolGroup {
                        HoverTip(L("切换浅色 / 深色界面（Ctrl+Shift+D）")) {
                            ToolButton(
                                if (dark) L("浅色") else L("深色"),
                                icon = if (dark) "☀" else "☾",
                                onClick = { state.toggleChromeTheme() }
                            )
                        }
                        Box {
                            HoverTip(L("更多：新建 / 打开 / 导入 / 快捷键 / 关于")) {
                                ToolButton(L("更多"), icon = "⋯", onClick = { moreOpen = true })
                            }
                            DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                MenuItem(L("＋ 新建导图"), "Ctrl+N") { moreOpen = false; onNew() }
                                MenuItem(L("打开文件…"), "Ctrl+O") { moreOpen = false; onOpen() }
                                MenuItem(L("导入文件…"), "") { moreOpen = false; onImport() }
                                MenuDivider()
                                MenuItem(L("快捷键与操作帮助…"), "? / F1") { moreOpen = false; state.showShortcuts = true }
                                MenuItem(L("切换语言…"), "") { moreOpen = false; state.showLanguage = true }
                                MenuItem(L("切换浅色 / 深色界面"), "Ctrl+Shift+D") { moreOpen = false; state.toggleChromeTheme() }
                                if (state.chromeTheme != "auto") {
                                    MenuItem(L("界面主题跟随导图"), "") { moreOpen = false; state.restoreAutoChromeTheme() }
                                }
                                MenuDivider()
                                MenuItem(L("专注模式（隐藏两侧面板）"), "F9") { moreOpen = false; state.toggleFocusMode() }
                                MenuDivider()
                                MenuItem(L("关于 HelloMind"), "") { moreOpen = false; state.showAbout = true }
                                MenuItem(L("返回主页"), "") { moreOpen = false; onHome() }
                            }
                        }
                    }
                }
            } else {
                HoverTip(if (state.showOutline) L("点击收起大纲视图（Alt+1）") else L("点击展开大纲视图（Alt+1）")) {
                    ToolButton(L("大纲"), onClick = { state.toggleOutlinePanel() }, active = state.showOutline)
                }
                HSpace(2.dp)
                HoverTip(if (state.showInspector) L("点击收起属性面板（Alt+2）") else L("点击展开属性面板（Alt+2）")) {
                    ToolButton(L("属性"), onClick = { state.toggleInspectorPanel() }, active = state.showInspector)
                }
                HSpace(2.dp)
                ToolButton(L("主页"), onClick = onHome)
            }
        }
        if (compact) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchBox(state, matchCount, matchIndex, width = 210.dp, onStep = onSearchStep)
                HSpace(6.dp)
                ToolButton(L("撤销"), onClick = { state.undo() }, enabled = state.canUndo)
                ToolButton(L("重做"), onClick = { state.redo() }, enabled = state.canRedo)
                HSpace(4.dp)
                ToolButton(L("＋ 新建"), onClick = onNew)
                ToolButton(L("打开"), onClick = onOpen)
                ToolButton(L("导入"), onClick = onImport)
                ToolButton(L("保存"), onClick = onSave, accent = Brand.Indigo)
                Box {
                    ToolButton(L("导出 ▾"), onClick = { exportOpen = true })
                    ExportMenu(exportOpen, { exportOpen = false }, onExport, state.lastExportExt)
                }
                ToolButton(L("模板"), icon = "▦", onClick = { state.showTemplates = true })
                ToolButton(L("更多"), icon = "⋯", onClick = { moreOpen = true })
                ToolButton(if (dark) L("浅色") else L("深色"), icon = if (dark) "☀" else "☾", onClick = { state.toggleChromeTheme() })
                ToolButton(L("快捷键"), icon = "?", onClick = { state.showShortcuts = true })
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    MenuItem(L("快捷键与操作帮助…"), "? / F1") { moreOpen = false; state.showShortcuts = true }
                    MenuItem(L("切换语言…"), "") { moreOpen = false; state.showLanguage = true }
                    MenuItem(L("切换浅色 / 深色界面"), "Ctrl+Shift+D") { moreOpen = false; state.toggleChromeTheme() }
                    if (state.chromeTheme != "auto") {
                        MenuItem(L("界面主题跟随导图"), "") { moreOpen = false; state.restoreAutoChromeTheme() }
                    }
                    MenuDivider()
                    MenuItem(L("专注模式（隐藏两侧面板）"), "F9") { moreOpen = false; state.toggleFocusMode() }
                    MenuItem(L("关于 HelloMind"), "") { moreOpen = false; state.showAbout = true }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)))
    }
}

@Composable
private fun ToolGroup(content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape)
            .padding(horizontal = 3.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

@Composable
private fun MenuItem(label: String, shortcut: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 13.sp)
                if (shortcut.isNotEmpty()) {
                    HSpace(16.dp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        shortcut, fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }
        },
        onClick = onClick
    )
}

@Composable
private fun MenuDivider() {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    )
}

@Composable
private fun VDivider() {
    Box(
        Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.8f))
    )
}

@Composable
private fun SearchBox(
    state: EditorState,
    matchCount: Int,
    matchIndex: Int,
    width: androidx.compose.ui.unit.Dp,
    onStep: (Boolean) -> Unit
) {
    val hasQuery = state.searchQuery.isNotEmpty()
    SoftTextField(
        value = state.searchQuery,
        onValueChange = { state.searchQuery = it },
        placeholder = L("搜索主题（Ctrl+F）"),
        onEnter = { onStep(true) },
        onShiftEnter = { onStep(false) },
        onEscape = { state.searchQuery = "" },
        focusToken = state.searchFocusToken,
        trailingWidth = if (hasQuery) 66.dp else 0.dp,
        modifier = Modifier.width(width),
        trailing = if (!hasQuery) null else ({
            Row(verticalAlignment = Alignment.CenterVertically) {
                val counterLabel = when {
                    matchCount == 0 -> "0"
                    matchIndex >= 0 -> "${matchIndex + 1}/$matchCount"
                    else -> L("{0} 处", matchCount)
                }
                Text(
                    counterLabel,
                    fontSize = 11.sp,
                    color = if (matchCount == 0) MaterialTheme.colorScheme.onSurfaceVariant
                    else Brand.Indigo,
                    maxLines = 1
                )
                HSpace(2.dp)
                HoverTip(L("清空搜索（Esc）")) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).clickable { state.searchQuery = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("×", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        })
    )
}

@Composable
private fun ExportMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onExport: (ExportKind) -> Unit,
    lastExt: String?
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        var lastGroup = ""
        ExportKind.entries.forEach { k ->
            if (k.group != lastGroup) {
                if (lastGroup.isNotEmpty()) MenuDivider()
                Text(
                    k.group,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 2.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                lastGroup = k.group
            }
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${k.label}  (.${k.ext})", fontSize = 13.sp)
                        if (k.ext.equals(lastExt, ignoreCase = true)) {
                            HSpace(8.dp)
                            Text(
                                L("上次"), fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                color = Brand.Indigo,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Brand.Indigo.copy(alpha = 0.12f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                onClick = { onDismiss(); onExport(k) }
            )
        }
        MenuDivider()
        Text(
            L("Ctrl+Shift+E 再次导出上次格式"),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun StatusBar(state: EditorState, matchCount: Int, showHints: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(30.dp).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            L("{0} · {1}", state.sheet.structure.label, L(state.theme.name)),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
        )
        HSpace(12.dp)
        Text(
            L("主题 {0} · 可见 {1}", state.sheet.root.countAll(), state.sheet.root.countVisible()),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
        )
        Spacer(Modifier.weight(1f))
        val q = state.searchQuery.trim()
        if (q.isNotEmpty()) {
            Text(
                L("搜索“{0}”命中 {1} 处", q, matchCount) + if (matchCount > 0) L(" · 回车下一个 / Shift+回车上一个") else "",
                fontSize = 11.sp, color = Brand.Indigo, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            HSpace(12.dp)
        }
        if (showHints) {
            Text(
                L("双击编辑 · Tab 子主题 · Enter 同级 · F2 编辑 · F 居中 · 滚轮缩放 · ? 快捷键"),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
