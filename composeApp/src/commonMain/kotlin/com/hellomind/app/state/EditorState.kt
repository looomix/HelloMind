package com.hellomind.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hellomind.app.io.DocCodec
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.Ids
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Summary
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.Templates
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.addChild
import com.hellomind.app.model.ancestorsOf
import com.hellomind.app.model.blankSheet
import com.hellomind.app.model.findById
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.insertAfter
import com.hellomind.app.model.moveBy
import com.hellomind.app.model.pruneDanglingRelations
import com.hellomind.app.model.removeById
import com.hellomind.app.model.updateById
import com.hellomind.app.model.updateRoot
import com.hellomind.app.platform.nowMillis
import com.hellomind.app.platform.platformName

enum class Screen { HOME, EDITOR }

class EditorState {
    var doc by mutableStateOf(MindMapDoc(sheets = listOf(blankSheet())))
        private set
    var sheetIndex by mutableStateOf(0)
    var selectedId by mutableStateOf<String?>(null)
    var editingId by mutableStateOf<String?>(null)
    var editingDraft by mutableStateOf("")
    var fileName by mutableStateOf<String?>(null)
    var dirty by mutableStateOf(false)
    var screen by mutableStateOf(Screen.HOME)
    var showTemplates by mutableStateOf(false)
    var showAbout by mutableStateOf(false)
    var showOutline by mutableStateOf(platformName() != "Android")
    var showInspector by mutableStateOf(platformName() != "Android")
    var searchQuery by mutableStateOf("")
    var toast by mutableStateOf<String?>(null)
    var fitToken by mutableStateOf(0)
    var focusToken by mutableStateOf(0)
    var focusId by mutableStateOf<String?>(null)

    val undoStack = mutableStateListOf<MindMapDoc>()
    val redoStack = mutableStateListOf<MindMapDoc>()
    private var coalesceKey: String? = null
    private var coalesceAt: Long = 0L

    val sheet: Sheet get() = doc.sheets.getOrElse(sheetIndex) { doc.sheets.first() }
    val theme: MindTheme get() = Themes.byId(sheet.themeId)
    val selected: Topic? get() = selectedId?.let { sheet.root.findById(it) }
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    init {
        val s = blankSheet()
        doc = MindMapDoc(sheets = listOf(s))
        selectedId = s.root.id
    }

    fun toast(msg: String) { toast = msg }

    // ------------------------------------------------------------------ history

    fun edit(coalesceKey: String? = null, block: (Sheet) -> Sheet) {
        val now = nowMillis()
        val coalesce = coalesceKey != null && coalesceKey == this.coalesceKey && now - coalesceAt < 1500
        if (!coalesce) {
            undoStack.add(doc)
            if (undoStack.size > 120) undoStack.removeAt(0)
            redoStack.clear()
        }
        this.coalesceKey = coalesceKey
        coalesceAt = now
        val old = sheet
        val updated = block(old)
        if (updated === old) return
        doc = doc.copy(sheets = doc.sheets.mapIndexed { i, s -> if (i == sheetIndex) updated else s })
        dirty = true
    }

    fun editTree(coalesceKey: String? = null, transform: (Topic) -> Topic) =
        edit(coalesceKey) { it.updateRoot(transform) }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(doc)
        doc = undoStack.removeAt(undoStack.lastIndex)
        coalesceKey = null
        afterHistory()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(doc)
        doc = redoStack.removeAt(redoStack.lastIndex)
        coalesceKey = null
        afterHistory()
    }

    private fun afterHistory() {
        editingId = null
        val sel = selectedId
        if (sel == null || sheet.root.findById(sel) == null) selectedId = sheet.root.id
        dirty = true
    }

    // ------------------------------------------------------------------ documents

    fun newBlank() {
        val s = blankSheet()
        doc = MindMapDoc(sheets = listOf(s))
        sheetIndex = 0
        fileName = null
        dirty = false
        undoStack.clear()
        redoStack.clear()
        selectedId = s.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
    }

    fun fromTemplate(t: TemplateInfo) {
        doc = Templates.createDocument(t)
        sheetIndex = 0
        fileName = null
        dirty = true
        undoStack.clear()
        redoStack.clear()
        selectedId = sheet.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
    }

    fun openDoc(name: String, newDoc: MindMapDoc) {
        doc = newDoc
        sheetIndex = 0
        fileName = name
        dirty = false
        undoStack.clear()
        redoStack.clear()
        selectedId = sheet.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
        toast("已打开 $name")
    }

    fun markSaved(name: String) {
        fileName = name
        dirty = false
        toast("已保存：$name")
    }

    fun suggestedHmmName(): String = DocCodec.sanitizeFileName(sheet.title.ifBlank { "未命名导图" }) + "." + DocCodec.EXTENSION

    fun setSheetTitle(title: String) {
        edit { it.copy(title = title) }
    }

    // ------------------------------------------------------------------ selection / editing

    fun select(id: String?) {
        selectedId = id
        if (editingId != null && editingId != id) editingId = null
    }

    fun startEdit(id: String? = selectedId) {
        if (id == null) return
        val node = sheet.root.findById(id) ?: return
        selectedId = id
        editingDraft = node.title
        editingId = id
    }

    fun cancelEdit() { editingId = null }

    fun commitEdit(newTitle: String? = null) {
        val id = editingId ?: return
        val titleRaw = newTitle ?: editingDraft
        editingId = null
        val title = titleRaw.trim().ifEmpty { "未命名" }
        val cur = sheet.root.findById(id) ?: return
        if (cur.title == title) return
        editTree { root -> root.updateById(id) { it.copy(title = title) } }
    }

    // ------------------------------------------------------------------ topic ops

    fun addChild() {
        val parentId = selectedId ?: sheet.root.id
        val parent = sheet.root.findById(parentId) ?: return
        val t = Topic(id = Ids.next(), title = "")
        editTree { root -> root.addChild(parent.id, t) }
        selectedId = t.id
        editingDraft = ""
        editingId = t.id
    }

    fun addSibling() {
        val selId = selectedId
        val rootId = sheet.root.id
        if (selId == null || selId == rootId) { addChild(); return }
        val t = Topic(id = Ids.next(), title = "")
        editTree { root -> root.insertAfter(selId, t) }
        selectedId = t.id
        editingDraft = ""
        editingId = t.id
    }

    fun deleteSelected() {
        val id = selectedId ?: return
        if (id == sheet.root.id) { toast("中心主题不能删除"); return }
        val parentId = sheet.root.findParentOf(id)?.id
        val (newRoot, removed) = sheet.root.removeById(id)
        if (removed == null) return
        edit { s -> s.copy(root = newRoot).pruneDanglingRelations() }
        selectedId = parentId ?: newRoot.id
        editingId = null
    }

    fun toggleCollapse(id: String? = selectedId) {
        if (id == null) return
        val node = sheet.root.findById(id) ?: return
        if (node.children.isEmpty()) return
        editTree { root -> root.updateById(id) { it.copy(collapsed = !it.collapsed) } }
    }

    fun moveSelected(delta: Int) {
        val id = selectedId ?: return
        editTree { root -> root.moveBy(id, delta) }
    }

    fun setStructure(s: StructureType) {
        if (sheet.structure == s) return
        edit { it.copy(structure = s) }
        fitToken++
    }

    fun setTheme(id: String) {
        if (sheet.themeId == id) return
        edit { it.copy(themeId = id) }
    }

    fun updateSelected(coalesceKey: String? = null, block: (Topic) -> Topic) {
        val id = selectedId ?: return
        editTree(if (coalesceKey != null) coalesceKey + ":" + id else null) { root -> root.updateById(id, block) }
    }

    fun toggleMarker(marker: String) {
        updateSelected { t ->
            t.copy(markers = if (marker in t.markers) t.markers - marker else t.markers + marker)
        }
    }

    fun addLabel(text: String) {
        val lb = text.trim()
        if (lb.isEmpty()) return
        updateSelected { t -> if (lb in t.labels) t else t.copy(labels = t.labels + lb) }
    }

    fun removeLabel(label: String) {
        updateSelected { t -> t.copy(labels = t.labels - label) }
    }

    fun toggleTask() {
        updateSelected { t -> t.copy(task = if (t.task == null) TaskInfo(0, 0) else null) }
    }

    fun setTaskProgress(v: Int) {
        updateSelected(coalesceKey = "task") { t -> t.copy(task = (t.task ?: TaskInfo()).copy(progress = v.coerceIn(0, 100))) }
    }

    fun setTaskPriority(p: Int) {
        updateSelected { t -> t.copy(task = (t.task ?: TaskInfo()).copy(priority = p)) }
    }

    fun setFontSize(size: Int?) {
        updateSelected { t -> t.copy(style = mergeStyle(t.style) { it.copy(fontSize = size) }) }
    }

    fun toggleBold() {
        updateSelected { t ->
            val cur = t.style?.bold ?: (depthOf(t.id) <= 1)
            t.copy(style = mergeStyle(t.style) { it.copy(bold = !cur) })
        }
    }

    fun setFill(hex: String?) {
        updateSelected { t -> t.copy(style = mergeStyle(t.style) { it.copy(fill = hex) }) }
    }

    fun setTextColor(hex: String?) {
        updateSelected { t -> t.copy(style = mergeStyle(t.style) { it.copy(textColor = hex) }) }
    }

    fun resetStyle() {
        updateSelected { it.copy(style = null) }
    }

    private fun mergeStyle(cur: TopicStyle?, transform: (TopicStyle) -> TopicStyle): TopicStyle =
        transform(cur ?: TopicStyle())

    fun depthOf(id: String): Int {
        val path = sheet.root.ancestorsOf(id)
        return (path.size - 1).coerceAtLeast(0)
    }

    fun toggleBoundaryOnSelected() {
        val id = selectedId ?: return
        edit { s ->
            if (s.boundaries.any { id in it.topics }) {
                s.copy(boundaries = s.boundaries.filter { id !in it.topics })
            } else {
                s.copy(boundaries = s.boundaries + Boundary(Ids.next("b"), listOf(id), "重点"))
            }
        }
    }

    fun addSummaryOnSelected() {
        val id = selectedId ?: return
        val node = sheet.root.findById(id) ?: return
        if (node.children.isEmpty()) { toast("请选择一个有子主题的节点"); return }
        val childIds = node.children.map { it.id }
        edit { s -> s.copy(summaries = s.summaries + Summary(Ids.next("sm"), childIds, "概要")) }
    }

    fun beginSearchJump(matches: List<String>) {
        if (matches.isEmpty()) return
        val cur = selectedId
        val idx = matches.indexOf(cur)
        val next = matches[(idx + 1) % matches.size]
        selectedId = next
        editingId = null
        focusId = next
        focusToken++
    }

    fun requestFit() { fitToken++ }
}
