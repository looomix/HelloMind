package com.hellomind.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hellomind.app.i18n.AppLanguage
import com.hellomind.app.i18n.I18n
import com.hellomind.app.i18n.L
import com.hellomind.app.io.DocCodec
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.Ids
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.QuickStyles
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Summary
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.Themes
import com.hellomind.app.model.toHexColor
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.Templates
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.addChild
import com.hellomind.app.model.ancestorsOf
import com.hellomind.app.model.blankSheet
import com.hellomind.app.model.countAll
import com.hellomind.app.model.findById
import com.hellomind.app.model.findParentOf
import com.hellomind.app.model.indexOfChild
import com.hellomind.app.model.insertAfter
import com.hellomind.app.model.mapAll
import com.hellomind.app.model.markerGroupOf
import com.hellomind.app.model.moveBy
import com.hellomind.app.model.pruneDanglingRelations
import com.hellomind.app.model.removeById
import com.hellomind.app.model.updateById
import com.hellomind.app.model.updateRoot
import com.hellomind.app.platform.AppStorage
import com.hellomind.app.platform.nowMillis
import com.hellomind.app.platform.platformName
import com.hellomind.app.platform.systemLanguageId

enum class Screen { HOME, EDITOR }

class EditorState(
    /** Tests can turn this off so panel shortcuts never touch the real user prefs file. */
    private val persistEnabled: Boolean = true
) {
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
    var showShortcuts by mutableStateOf(false)
    var showLanguage by mutableStateOf(false)

    private val rawPrefs: String? =
        if (!persistEnabled) null else runCatching { AppStorage.readPrefs() }.getOrNull()

    private val storedPrefs: UiPrefs? =
        rawPrefs?.let { UiPrefsCodec.decode(it) }

    init {
        // A corrupt prefs file is preserved for diagnosis and replaced on the next successful write.
        if (persistEnabled && !rawPrefs.isNullOrBlank() && storedPrefs == null) {
            runCatching { AppStorage.quarantinePrefs() }
        }
    }

    var showOutline by mutableStateOf(storedPrefs?.showOutline ?: (platformName() != "Android"))
    var showInspector by mutableStateOf(storedPrefs?.showInspector ?: (platformName() != "Android"))
    var outlineWidthDp by mutableStateOf((storedPrefs?.outlineWidthDp ?: DEFAULT_OUTLINE_DP).coerceIn(MIN_PANEL_DP, MAX_PANEL_DP))
    var inspectorWidthDp by mutableStateOf((storedPrefs?.inspectorWidthDp ?: DEFAULT_INSPECTOR_DP).coerceIn(MIN_PANEL_DP, MAX_PANEL_DP))
    var lastExportExt by mutableStateOf(storedPrefs?.lastExportExt)

    /** Explicit light/dark override for app chrome: "auto" follows the active map theme. */
    var chromeTheme by mutableStateOf(storedPrefs?.chromeTheme ?: "auto")
    var language by mutableStateOf(AppLanguage.fromId(storedPrefs?.language ?: systemLanguageId()))
    var lastDir by mutableStateOf(storedPrefs?.lastDir)
    var recentFiles by mutableStateOf(storedPrefs?.recentFiles ?: emptyList())
    var recentTemplates by mutableStateOf(storedPrefs?.recentTemplates ?: emptyList())
    var favoriteTemplates by mutableStateOf(storedPrefs?.favoriteTemplates ?: emptyList())

    /** Mirrors the editor's narrow-window layout flag so shortcuts and toggles agree with the UI. */
    var narrowWindow by mutableStateOf(false)
    /** Layout auto-collapsed the inspector because the window became narrow; restore it when it widens. */
    var autoClosedInspector by mutableStateOf(false)
    /** Panel visibility saved while focus mode hides both panels (null = not in focus mode). */
    var focusModeRestore: Pair<Boolean, Boolean>? = null
    /** Epoch millis of the last successful save / open; shown in the title status pill. */
    var savedAt by mutableStateOf<Long?>(null)

    var searchFocusToken by mutableStateOf(0)
    var searchStepToken by mutableStateOf(0)
    var searchStepForward by mutableStateOf(true)
    var zoomInToken by mutableStateOf(0)
    var zoomOutToken by mutableStateOf(0)
    var zoomResetToken by mutableStateOf(0)
    var focusSelectedToken by mutableStateOf(0)
    var fitSelectedToken by mutableStateOf(0)
    var viewportBackToken by mutableStateOf(0)
    var viewportForwardToken by mutableStateOf(0)
    /** True while the canvas has had no pointer activity for a couple of seconds (floating chrome fades). */
    var canvasIdle by mutableStateOf(false)

    var searchQuery by mutableStateOf("")
    var toast by mutableStateOf<String?>(null)
    var toastActionLabel by mutableStateOf<String?>(null)
    var toastAction by mutableStateOf<(() -> Unit)?>(null)
    var toastDurationMs by mutableStateOf(2200L)
    var fitToken by mutableStateOf(0)
    var focusToken by mutableStateOf(0)
    var focusId by mutableStateOf<String?>(null)

    /** Number of text inputs (search box / inspector fields) currently holding keyboard focus. */
    var inputFocusCount by mutableStateOf(0)
        private set

    val undoStack = mutableStateListOf<MindMapDoc>()
    val redoStack = mutableStateListOf<MindMapDoc>()
    private var lastCoalesceKey: String? = null
    private var lastCoalesceAt: Long = 0L

    /** Snapshot of the document at the last save / open / new; null means "never saved" (always dirty). */
    private var savedDoc: MindMapDoc? = null

    val sheet: Sheet get() = doc.sheets.getOrElse(sheetIndex) { doc.sheets.first() }
    val theme: MindTheme get() = Themes.byId(sheet.themeId)
    val selected: Topic? get() = selectedId?.let { sheet.root.findById(it) }
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    /** True only when the current document has a real saved/opened file behind it (a new blank map has none). */
    val savedToFile: Boolean get() = !dirty && (fileName != null || savedAt != null)

    init {
        I18n.current = language
        val s = blankSheet()
        doc = MindMapDoc(sheets = listOf(s))
        savedDoc = doc
        selectedId = s.root.id
    }

    /** Switch UI language immediately and remember the choice across launches. */
    fun changeLanguage(lang: AppLanguage) {
        if (language == lang) return
        language = lang
        I18n.current = lang
        persistPrefs()
        toast(L("已切换语言：{0}", lang.nativeName))
    }

    fun toast(
        msg: String,
        actionLabel: String? = null,
        durationMs: Long = if (actionLabel != null) 3800L else 2200L,
        action: (() -> Unit)? = null
    ) {
        toast = msg
        toastActionLabel = actionLabel
        toastAction = if (actionLabel != null) action else null
        toastDurationMs = durationMs
    }

    fun clearToast() {
        toast = null
        toastActionLabel = null
        toastAction = null
        toastDurationMs = 2200L
    }

    fun onInputFocus(focused: Boolean) {
        inputFocusCount = (inputFocusCount + if (focused) 1 else -1).coerceAtLeast(0)
    }

    // ------------------------------------------------------------------ side panels / UI prefs

    fun persistPrefs() {
        if (!persistEnabled) return
        val restore = focusModeRestore
        val p = UiPrefs(
            showOutline = restore?.first ?: showOutline,
            showInspector = restore?.second ?: showInspector,
            outlineWidthDp = outlineWidthDp,
            inspectorWidthDp = inspectorWidthDp,
            lastExportExt = lastExportExt,
            chromeTheme = chromeTheme,
            language = language.id,
            lastDir = lastDir,
            recentFiles = recentFiles,
            recentTemplates = recentTemplates,
            favoriteTemplates = favoriteTemplates
        )
        runCatching { AppStorage.writePrefs(UiPrefsCodec.encode(p)) }
    }

    /** Remember a template use (newest first) for the template center's "最近使用" section. */
    fun noteTemplateUsed(id: String) {
        if (id.isBlank()) return
        val next = (listOf(id) + recentTemplates.filterNot { it == id }).take(UiPrefsCodec.MAX_RECENT_TEMPLATES)
        if (next == recentTemplates) return
        recentTemplates = next
        persistPrefs()
    }

    fun toggleTemplateFavorite(id: String) {
        if (id.isBlank()) return
        favoriteTemplates = if (id in favoriteTemplates) {
            favoriteTemplates.filterNot { it == id }
        } else {
            (favoriteTemplates + id).take(UiPrefsCodec.MAX_FAVORITE_TEMPLATES)
        }
        persistPrefs()
    }

    /** True when the current chrome (home/editor + theme override) should render dark. */
    fun effectiveDarkChrome(): Boolean = when (chromeTheme) {
        "dark" -> true
        "light" -> false
        else -> screen == Screen.EDITOR && theme.dark
    }

    /** Ctrl+Shift+D / toolbar button: flip explicitly to the opposite of the current look. */
    fun toggleChromeTheme() {
        chromeTheme = if (effectiveDarkChrome()) "light" else "dark"
        persistPrefs()
        toast(if (chromeTheme == "dark") L("已切换为深色界面") else L("已切换为浅色界面"))
    }

    fun restoreAutoChromeTheme() {
        if (chromeTheme == "auto") return
        chromeTheme = "auto"
        persistPrefs()
        toast(L("界面主题已恢复为跟随导图"))
    }

    /** Remember the directory of the last opened/saved/exported file for the next picker. */
    fun noteLastDir(path: String?) {
        val dir = parentDirOf(path) ?: return
        if (dir == lastDir) return
        lastDir = dir
        persistPrefs()
    }

    /** Record an openable document in the home screen's recent list. Desktop paths only. */
    fun addRecent(name: String, path: String?, title: String? = null) {
        if (path.isNullOrBlank()) return
        val entry = RecentFile(
            name = name.ifBlank { path.substringAfterLast('/').substringAfterLast('\\') },
            path = path,
            title = title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.'),
            openedAt = nowMillis()
        )
        recentFiles = (listOf(entry) + recentFiles.filterNot { it.path == path })
            .take(UiPrefsCodec.MAX_RECENT)
        noteLastDir(path)
        persistPrefs()
    }

    fun removeRecent(path: String) {
        if (recentFiles.none { it.path == path }) return
        recentFiles = recentFiles.filterNot { it.path == path }
        persistPrefs()
    }

    fun clearRecentFiles() {
        if (recentFiles.isEmpty()) return
        recentFiles = emptyList()
        persistPrefs()
        toast(L("已清空最近打开"))
    }

    private fun parentDirOf(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val cut = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        if (cut <= 0) return null
        return path.substring(0, cut).ifBlank { null }
    }

    /** Manual toggle from the top bar or shortcut. Leaves focus mode if it was active. */
    fun toggleOutlinePanel() {
        val v = !showOutline
        showOutline = v
        autoClosedInspector = false
        focusModeRestore = null
        if (v && narrowWindow) showInspector = false
        persistPrefs()
    }

    fun toggleInspectorPanel() {
        val v = !showInspector
        showInspector = v
        focusModeRestore = null
        if (v) {
            autoClosedInspector = false
            if (narrowWindow) showOutline = false
        }
        persistPrefs()
    }

    fun showOutlinePanel() {
        if (!showOutline) {
            showOutline = true
            autoClosedInspector = false
            focusModeRestore = null
            if (narrowWindow) showInspector = false
            persistPrefs()
        }
    }

    fun hideOutlinePanel() {
        if (showOutline) {
            showOutline = false
            autoClosedInspector = false
            focusModeRestore = null
            persistPrefs()
        }
    }

    fun showInspectorPanel() {
        if (!showInspector) {
            showInspector = true
            autoClosedInspector = false
            focusModeRestore = null
            if (narrowWindow) showOutline = false
            persistPrefs()
        }
    }

    fun hideInspectorPanel() {
        if (showInspector) {
            showInspector = false
            focusModeRestore = null
            persistPrefs()
        }
    }

    /** F9: hide both side panels for a distraction-free canvas, or restore the previous combination. */
    fun toggleFocusMode() {
        val anyShown = showOutline || showInspector
        if (anyShown) {
            focusModeRestore = showOutline to showInspector
            showOutline = false
            showInspector = false
            // Do not let a narrow-window auto-collapse pop the inspector back open while in focus mode.
            autoClosedInspector = false
            toast(L("已进入专注模式（F9 恢复面板）"))
        } else {
            val (o, i) = focusModeRestore ?: (true to true)
            showOutline = o
            showInspector = if (narrowWindow && o) false else i
            focusModeRestore = null
            toast(L("已恢复面板"))
        }
        persistPrefs()
    }

    /** The narrow-layout warning offers a one-click restore of the auto-collapsed inspector. */
    fun restoreAutoClosedInspector() {
        autoClosedInspector = false
        showInspector = true
        if (narrowWindow) showOutline = false
        persistPrefs()
    }

    /** Esc leaves focus mode when no text field or search box is consuming the key. */
    fun exitFocusModeIfActive(): Boolean {
        if (focusModeRestore == null) return false
        toggleFocusMode()
        return true
    }

    fun noteExported(ext: String) {
        lastExportExt = ext
        persistPrefs()
    }

    fun requestSearchFocus() { searchFocusToken++ }

    fun requestSearchStep(forward: Boolean) {
        searchStepForward = forward
        searchStepToken++
    }

    fun requestFocusSelected() {
        if (selectedId != null) focusSelectedToken++
    }

    /** Ctrl+2 / zoom bar: frame the selected topic and its visible branch. */
    fun requestFitSelected() {
        if (selectedId == null) {
            toast(L("请先选择一个主题，再适应选中分支"))
            return
        }
        fitSelectedToken++
    }

    // ------------------------------------------------------------------ history

    /**
     * Apply [block] to the current sheet.
     * [coalesceKey] merges consecutive edits with the same key into one undo step.
     * When [timed] is true the key only merges within 1.5 s (used by sliders); otherwise it
     * merges until [breakCoalesce] is called (text input focus session).
     * No-op edits never push an undo snapshot and never clear the redo stack.
     */
    fun edit(coalesceKey: String? = null, timed: Boolean = false, block: (Sheet) -> Sheet) {
        val now = nowMillis()
        val coalesce = coalesceKey != null && coalesceKey == lastCoalesceKey && (!timed || now - lastCoalesceAt < 1500)
        val old = sheet
        val updated = block(old)
        if (updated === old) return
        if (!coalesce) {
            undoStack.add(doc)
            if (undoStack.size > MAX_HISTORY) undoStack.removeAt(0)
            redoStack.clear()
        }
        lastCoalesceKey = coalesceKey
        lastCoalesceAt = now
        doc = doc.copy(sheets = doc.sheets.mapIndexed { i, s -> if (i == sheetIndex) updated else s })
        dirty = savedDoc != doc
    }

    fun editTree(coalesceKey: String? = null, timed: Boolean = false, transform: (Topic) -> Topic) =
        edit(coalesceKey, timed) { it.updateRoot(transform) }

    /** End the current text-input merge session so the next edit starts a new undo step. */
    fun breakCoalesce() { lastCoalesceKey = null }

    fun undo() {
        if (editingId != null) commitEdit()
        if (undoStack.isEmpty()) return
        redoStack.add(doc)
        if (redoStack.size > MAX_HISTORY) redoStack.removeAt(0)
        doc = undoStack.removeAt(undoStack.lastIndex)
        afterHistory()
    }

    fun redo() {
        if (editingId != null) commitEdit()
        if (redoStack.isEmpty()) return
        undoStack.add(doc)
        if (undoStack.size > MAX_HISTORY) undoStack.removeAt(0)
        doc = redoStack.removeAt(redoStack.lastIndex)
        afterHistory()
    }

    /** Toast actions must not undo a newer edit after the user continued working. */
    fun undoIfLatest(preActionDoc: MindMapDoc) {
        if (undoStack.lastOrNull() === preActionDoc || undoStack.lastOrNull() == preActionDoc) {
            undo()
        } else {
            toast(L("后续已有新操作，请使用 Ctrl+Z 逐步撤销"))
        }
    }

    private fun afterHistory() {
        editingId = null
        lastCoalesceKey = null
        val sel = selectedId
        if (sel == null || sheet.root.findById(sel) == null) selectedId = sheet.root.id
        else ensureSelectionVisible()
        dirty = savedDoc != doc
    }

    /** Keep the selected topic inside the visible tree when a branch collapse hides it. */
    private fun ensureSelectionVisible() {
        val sel = selectedId ?: return
        val path = sheet.root.ancestorsOf(sel)
        if (path.isEmpty()) {
            selectedId = sheet.root.id
            return
        }
        var visible = path.first()
        for (node in path) {
            visible = node
            if (node.id != sel && node.collapsed) break
        }
        if (visible.id != sel) selectedId = visible.id
    }

    /** Commit any inline canvas edit before starting another operation. */
    private fun flushEdit() {
        if (editingId != null) commitEdit()
    }

    // ------------------------------------------------------------------ documents

    fun newBlank() {
        val s = blankSheet()
        doc = MindMapDoc(sheets = listOf(s))
        savedDoc = doc
        sheetIndex = 0
        fileName = null
        dirty = false
        savedAt = null
        undoStack.clear()
        redoStack.clear()
        lastCoalesceKey = null
        selectedId = s.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
    }

    fun fromTemplate(t: TemplateInfo) {
        doc = Templates.createDocument(t)
        savedDoc = null
        sheetIndex = 0
        fileName = null
        dirty = true
        savedAt = null
        undoStack.clear()
        redoStack.clear()
        lastCoalesceKey = null
        selectedId = sheet.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
        noteTemplateUsed(t.id)
    }

    fun openDoc(name: String, newDoc: MindMapDoc, path: String? = null) {
        doc = newDoc
        savedDoc = newDoc
        sheetIndex = 0
        fileName = name
        dirty = false
        savedAt = nowMillis()
        undoStack.clear()
        redoStack.clear()
        lastCoalesceKey = null
        selectedId = sheet.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
        if (path != null) addRecent(name, path, sheet.title)
        toast(L("已打开 {0}", name))
    }

    /** Restore a crash-recovery snapshot: content is treated as unsaved. */
    fun restoreRecovered(recovered: MindMapDoc) {
        doc = recovered
        savedDoc = null
        sheetIndex = 0
        fileName = null
        dirty = true
        savedAt = null
        undoStack.clear()
        redoStack.clear()
        lastCoalesceKey = null
        selectedId = sheet.root.id
        editingId = null
        searchQuery = ""
        screen = Screen.EDITOR
        showTemplates = false
        fitToken++
        toast(L("已恢复上次未保存的编辑"))
    }

    /**
     * Leave the editor for the home screen and drop the in-memory document, so a later
     * "new / open / template" from home does not ask again about changes the user already discarded.
     */
    fun discardToHome() {
        val s = blankSheet()
        doc = MindMapDoc(sheets = listOf(s))
        savedDoc = doc
        sheetIndex = 0
        fileName = null
        dirty = false
        savedAt = null
        undoStack.clear()
        redoStack.clear()
        lastCoalesceKey = null
        selectedId = s.root.id
        editingId = null
        searchQuery = ""
        showTemplates = false
        screen = Screen.HOME
    }

    fun markSaved(name: String, path: String? = null, title: String? = null) {
        fileName = name
        savedDoc = doc
        dirty = false
        savedAt = nowMillis()
        lastCoalesceKey = null
        if (path != null) addRecent(name, path, title ?: sheet.title)
        toast(L("已保存：{0}", name))
    }

    /** Current sheet title turned into a safe file name (no extension). */
    fun safeSheetTitle(): String = DocCodec.sanitizeFileName(sheet.title.ifBlank { L("未命名导图") })

    fun suggestedHmmName(): String = safeSheetTitle() + "." + DocCodec.EXTENSION

    /**
     * File name used by "save". The document is always written as `.hmm`, so saving a document
     * that was opened from `.xmind` / `.md` / ... must not overwrite the source file with ZIP data.
     */
    fun saveTargetName(): String {
        val cur = fileName
        return if (cur != null && cur.endsWith("." + DocCodec.EXTENSION, ignoreCase = true)) cur else suggestedHmmName()
    }

    fun setSheetTitle(title: String) {
        val t = title.trim().ifEmpty { L("未命名导图") }
        if (sheet.title == t) return
        edit { it.copy(title = t) }
    }

    // ------------------------------------------------------------------ selection / editing

    fun select(id: String?) {
        if (editingId != null && editingId != id) commitEdit()
        selectedId = id
    }

    fun startEdit(id: String? = selectedId) {
        if (editingId != null && editingId != id) commitEdit()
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
        lastCoalesceKey = null
        val title = titleRaw.trim().ifEmpty { L("未命名") }
        val cur = sheet.root.findById(id) ?: return
        if (cur.title == title) return
        editTree { root -> root.updateById(id) { it.copy(title = title) } }
    }

    // ------------------------------------------------------------------ topic ops

    fun addChild() {
        flushEdit()
        val parentId = selectedId ?: sheet.root.id
        val parent = sheet.root.findById(parentId) ?: return
        val t = Topic(id = Ids.next(), title = "")
        editTree { root -> root.addChild(parent.id, t) }
        selectedId = t.id
        editingDraft = ""
        editingId = t.id
    }

    fun addSibling() {
        flushEdit()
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
        flushEdit()
        val id = selectedId ?: return
        if (id == sheet.root.id) { toast(L("中心主题不能删除")); return }
        val parentId = sheet.root.findParentOf(id)?.id
        val (newRoot, removed) = sheet.root.removeById(id)
        if (removed == null) return
        val beforeDoc = doc
        edit { s -> s.copy(root = newRoot).pruneDanglingRelations() }
        selectedId = parentId ?: newRoot.id
        editingId = null
        val deleted = removed.countAll()
        toast(
            if (deleted > 1) L("已删除 {0} 个主题（含子树）", deleted) else L("已删除主题"),
            actionLabel = L("撤销"),
            action = { undoIfLatest(beforeDoc) }
        )
    }

    fun toggleCollapse(id: String? = selectedId) {
        flushEdit()
        if (id == null) return
        val node = sheet.root.findById(id) ?: return
        if (node.children.isEmpty()) return
        val collapsing = !node.collapsed
        editTree { root -> root.updateById(id) { it.copy(collapsed = collapsing) } }
        if (collapsing) {
            val sel = selectedId
            if (sel != null && sel != id && node.findById(sel) != null) selectedId = id
        }
    }

    fun moveSelected(delta: Int) {
        flushEdit()
        val id = selectedId ?: return
        val parent = sheet.root.findParentOf(id) ?: run { toast(L("中心主题不能移动")); return }
        val idx = parent.indexOfChild(id)
        val target = idx + delta
        if (idx < 0 || target < 0 || target >= parent.children.size) {
            toast(if (delta < 0) L("已在最前") else L("已在最后"))
            return
        }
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

    fun updateSelected(coalesceKey: String? = null, timed: Boolean = false, block: (Topic) -> Topic) {
        flushEdit()
        val id = selectedId ?: return
        editTree(if (coalesceKey != null) "$coalesceKey:$id" else null, timed) { root -> root.updateById(id, block) }
    }

    fun finishTitleSession() {
        updateSelected("title") { it.copy(title = it.title.trim().ifEmpty { L("未命名") }) }
        breakCoalesce()
    }

    fun toggleMarker(marker: String) {
        updateSelected { t ->
            if (marker in t.markers) {
                t.copy(markers = t.markers - marker)
            } else {
                val group = markerGroupOf(marker)
                // Exclusive groups (priority, progress, face, flag, star) accept one mark at a time.
                val kept = if (group?.exclusive == true) {
                    t.markers.filterNot { markerGroupOf(it)?.id == group.id }
                } else {
                    t.markers
                }
                t.copy(markers = kept + marker)
            }
        }
    }

    fun addLabel(text: String): Boolean {
        val id = selectedId ?: return false
        val lb = text.trim()
        if (lb.isEmpty()) return false
        val cur = sheet.root.findById(id) ?: return false
        if (lb in cur.labels) { toast(L("标签已存在")); return false }
        return addLabelTo(id, lb)
    }

    private fun addLabelTo(id: String, label: String): Boolean {
        val lb = label.trim()
        if (lb.isEmpty()) return false
        val cur = sheet.root.findById(id) ?: return false
        if (lb in cur.labels) return false
        editTree { root ->
            root.updateById(id) { t ->
                if (lb in t.labels) t else t.copy(labels = t.labels + lb)
            }
        }
        return true
    }

    fun removeLabel(label: String) {
        val id = selectedId ?: return
        val cur = sheet.root.findById(id) ?: return
        if (label !in cur.labels) return
        val beforeDoc = doc
        updateSelected { t -> t.copy(labels = t.labels - label) }
        toast(L("已移除标签“{0}”", label), actionLabel = L("撤销")) { undoIfLatest(beforeDoc) }
    }

    fun toggleTask() {
        updateSelected { t -> t.copy(task = if (t.task == null) TaskInfo(0, 0) else null) }
    }

    fun setTaskProgress(v: Int) {
        updateSelected(coalesceKey = "task", timed = true) { t ->
            t.copy(task = (t.task ?: TaskInfo()).copy(progress = v.coerceIn(0, 100)))
        }
    }

    fun setTaskPriority(p: Int) {
        updateSelected { t -> t.copy(task = (t.task ?: TaskInfo()).copy(priority = p.coerceIn(0, 3))) }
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

    /** Apply one of the six one-tap topic style presets; font size is kept, fill/text color/bold follow the preset. */
    fun applyQuickStyle(presetId: String) {
        val preset = QuickStyles.byId(presetId) ?: return
        val sel = selected ?: return
        val depth = depthOf(sel.id)
        val fill = preset.fill(theme, depth).toHexColor()
        val text = preset.text(theme, depth).toHexColor()
        updateSelected { t ->
            t.copy(style = mergeStyle(t.style) {
                it.copy(fill = fill, textColor = text, bold = preset.bold)
            })
        }
    }

    fun resetStyle() {
        updateSelected { it.copy(style = null) }
    }

    fun resetFontStyle() {
        updateSelected { t ->
            val st = t.style ?: return@updateSelected t
            val next = st.copy(fontSize = null, bold = null)
            t.copy(style = next.takeIf { it != TopicStyle() })
        }
    }

    private fun mergeStyle(cur: TopicStyle?, transform: (TopicStyle) -> TopicStyle): TopicStyle =
        transform(cur ?: TopicStyle())

    fun depthOf(id: String): Int {
        val path = sheet.root.ancestorsOf(id)
        return (path.size - 1).coerceAtLeast(0)
    }

    fun toggleBoundaryOnSelected() {
        flushEdit()
        val id = selectedId ?: return
        edit { s ->
            if (s.boundaries.any { id in it.topics }) {
                s.copy(boundaries = s.boundaries.filter { id !in it.topics })
            } else {
                s.copy(boundaries = s.boundaries + Boundary(Ids.next("b"), listOf(id), L("重点")))
            }
        }
    }

    fun addSummaryOnSelected() {
        flushEdit()
        val id = selectedId ?: return
        val node = sheet.root.findById(id) ?: return
        if (node.children.isEmpty()) { toast(L("请选择一个有子主题的节点")); return }
        val childIds = node.children.map { it.id }
        edit { s -> s.copy(summaries = s.summaries + Summary(Ids.next("sm"), childIds, L("概要"))) }
    }

    /** Inline rename from the outline panel (double-click). No-op when unchanged. */
    fun renameTopic(id: String, title: String) {
        flushEdit()
        val t = title.trim().ifEmpty { L("未命名") }
        val cur = sheet.root.findById(id) ?: return
        if (cur.title == t) return
        lastCoalesceKey = null
        editTree { root -> root.updateById(id) { it.copy(title = t) } }
    }

    /**
     * Collapse or expand every branch in one undoable step. The root itself always stays
     * expanded so the map never becomes a single unexplainable stub.
     */
    fun setAllCollapsed(collapsed: Boolean) {
        flushEdit()
        val oldRoot = sheet.root
        val newRoot = oldRoot.mapAll { t ->
            when {
                t.id == oldRoot.id -> if (t.collapsed) t.copy(collapsed = false) else t
                collapsed && t.children.isNotEmpty() -> if (t.collapsed) t else t.copy(collapsed = true)
                !collapsed && t.collapsed -> t.copy(collapsed = false)
                else -> t
            }
        }
        if (newRoot == oldRoot) return
        lastCoalesceKey = null
        edit { s -> s.copy(root = newRoot) }
        ensureSelectionVisible()
    }

    fun beginSearchJump(matches: List<String>, forward: Boolean = true) {
        flushEdit()
        if (matches.isEmpty()) return
        val cur = selectedId
        val idx = matches.indexOf(cur)
        val next = when {
            idx < 0 -> if (forward) matches.first() else matches.last()
            forward -> matches[(idx + 1) % matches.size]
            else -> matches[(idx + matches.size - 1) % matches.size]
        }
        selectedId = next
        editingId = null
        focusId = next
        focusToken++
    }

    fun requestFit() { fitToken++ }

    companion object {
        const val MAX_HISTORY = 120
        const val DEFAULT_OUTLINE_DP = 256f
        const val DEFAULT_INSPECTOR_DP = 308f
        const val MIN_PANEL_DP = 190f
        const val MAX_PANEL_DP = 520f
    }
}