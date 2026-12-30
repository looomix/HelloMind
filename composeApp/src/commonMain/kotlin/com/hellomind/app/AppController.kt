package com.hellomind.app

import com.hellomind.app.i18n.L

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.hellomind.app.io.DocCodec
import com.hellomind.app.io.Exporters
import com.hellomind.app.io.TextCodec
import com.hellomind.app.io.XmindCodec
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.Templates
import com.hellomind.app.platform.AppStorage
import com.hellomind.app.platform.FileGate
import com.hellomind.app.platform.readLocalFile
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.RecentFile
import com.hellomind.app.state.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Glue between [EditorState], platform file dialogs, crash-recovery storage and global shortcuts.
 * Holds every action that can replace or close the current document so unsaved changes are guarded.
 */
class AppController(
    val state: EditorState,
    private val scope: CoroutineScope
) {
    var gate: FileGate? = null
    var onExit: (() -> Unit)? = null

    var showRename by mutableStateOf(false)
    var showUnsaved by mutableStateOf(false)
    var pendingRecovery by mutableStateOf<MindMapDoc?>(null)

    private var pendingAction: (() -> Unit)? = null
    private var started = false

    // ------------------------------------------------------------------ lifecycle

    fun onStart(launchMode: String?) {
        if (started) return
        started = true
        if (launchMode != null) {
            when (launchMode) {
                "--demo" -> Templates.byId("welcome")?.let { state.fromTemplate(it) }
                "--templates" -> state.showTemplates = true
                "--about" -> state.showAbout = true
            }
            return
        }
        scope.launch {
            val raw = withContext(Dispatchers.Default) {
                runCatching { AppStorage.readSnapshot() }.getOrNull()
            }
            val snap = raw?.takeIf { it.isNotBlank() }?.let { text ->
                runCatching { DocCodec.decodeFromString(text) }.getOrNull()
            }
            when {
                snap != null && snap.sheets.isNotEmpty() -> pendingRecovery = snap
                !raw.isNullOrBlank() -> withContext(Dispatchers.Default) {
                    runCatching { AppStorage.quarantineSnapshot() }
                }
                else -> withContext(Dispatchers.Default) { runCatching { AppStorage.clearSnapshot() } }
            }
        }
    }

    fun acceptRecovery() {
        val doc = pendingRecovery ?: return
        pendingRecovery = null
        state.restoreRecovered(doc)
        clearSnapshotAsync()
    }

    fun discardRecovery() {
        pendingRecovery = null
        clearSnapshotAsync()
    }

    private fun clearSnapshotAsync() {
        scope.launch { withContext(Dispatchers.Default) { runCatching { AppStorage.clearSnapshot() } } }
    }

    // ------------------------------------------------------------------ unsaved-changes guard

    private fun guard(proceed: () -> Unit) {
        // A canvas inline edit lives in editingDraft until committed: fold it into the document
        // first so the dirty check below and the following action never lose what was typed.
        state.commitEdit()
        if (state.dirty) {
            pendingAction = proceed
            showUnsaved = true
        } else {
            proceed()
        }
    }

    fun cancelUnsaved() {
        pendingAction = null
        showUnsaved = false
    }

    fun discardUnsavedAndContinue() {
        showUnsaved = false
        clearSnapshotAsync()
        val action = pendingAction
        pendingAction = null
        action?.invoke()
    }

    fun saveUnsavedAndContinue() {
        doSave { ok ->
            if (ok) {
                showUnsaved = false
                val action = pendingAction
                pendingAction = null
                action?.invoke()
            }
        }
    }

    // ------------------------------------------------------------------ navigation / document actions

    fun requestClose() {
        guard { onExit?.invoke() }
    }

    fun goHome() {
        guard {
            state.discardToHome()
            clearSnapshotAsync()
        }
    }

    fun newBlank() {
        guard {
            state.newBlank()
            clearSnapshotAsync()
        }
    }

    fun applyTemplate(t: TemplateInfo) {
        guard {
            state.fromTemplate(t)
            clearSnapshotAsync()
        }
    }

    fun open() {
        guard { pickOpen() }
    }

    private fun pickOpen() {
        val g = gate
        if (g == null) {
            state.toast(L("文件功能尚未就绪"))
            return
        }
        g.openFile(OPEN_EXTENSIONS, onResult = { name, bytes, path -> parseAsync(name, bytes, path) }, onError = { msg -> state.toast(msg) })
    }

    /** A file dropped onto the desktop window or opened from a recent-file card. */
    fun openExternal(name: String, bytes: ByteArray, path: String? = null) {
        guard { parseAsync(name, bytes, path) }
    }

    fun openRecent(entry: RecentFile) {
        if (entry.path.isBlank()) {
            state.toast(L("无法定位该文件，请重新打开"))
            return
        }
        guard {
            scope.launch {
                val res = withContext(Dispatchers.Default) { runCatching { readLocalFile(entry.path) } }
                val bytes = res.getOrNull()
                if (bytes == null) {
                    state.removeRecent(entry.path)
                    state.toast(L("文件已被移动或删除：{0}", entry.name))
                } else {
                    parseAsync(entry.name, bytes, entry.path)
                }
            }
        }
    }

    private fun parseAsync(name: String, bytes: ByteArray, path: String? = null) {
        scope.launch {
            val res = withContext(Dispatchers.Default) { runCatching { DocCodec.parseAny(name, bytes) } }
            res.onSuccess { doc ->
                if (doc == null || doc.sheets.isEmpty()) {
                    state.toast(L("无法识别该文件：{0}（支持 .hmm / .xmind / .md / .opml / .mm）", name))
                } else {
                    state.openDoc(name, doc, path)
                    clearSnapshotAsync()
                }
            }.onFailure { t ->
                state.toast(L("打开失败：{0}", describeError(t)))
            }
        }
    }

    fun doSave(onDone: ((Boolean) -> Unit)? = null) {
        val g = gate
        if (g == null) {
            state.toast(L("文件功能尚未就绪"))
            onDone?.invoke(false)
            return
        }
        // Commit any in-progress canvas edit so the saved bytes match what the user sees.
        state.commitEdit()
        val bytes = try {
            DocCodec.writeHmm(state.doc)
        } catch (t: Throwable) {
            state.toast(L("保存失败：{0}", describeError(t)))
            onDone?.invoke(false)
            return
        }
        val name = state.saveTargetName()
        g.saveFile(
            name,
            bytes,
            onDone = { ok, path ->
                if (ok) {
                    // The picker lets the user rename the file, so reflect the name actually written.
                    val savedName = path?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() } ?: name
                    state.markSaved(savedName, path, state.sheet.title)
                    clearSnapshotAsync()
                } else {
                    state.toast(L("已取消保存"))
                }
                onDone?.invoke(ok)
            },
            onError = { msg ->
                state.toast(msg)
                onDone?.invoke(false)
            }
        )
    }

    fun export(kind: ExportKind) {
        val g = gate
        if (g == null) {
            state.toast(L("文件功能尚未就绪"))
            return
        }
        // Fold an active inline edit into the document so exports include the latest text.
        state.commitEdit()
        val sheet = state.sheet
        val theme = state.theme
        val doc = state.doc
        val fileName = state.safeSheetTitle() + "." + kind.ext
        state.toast(L("正在导出 {0}…", kind.label))
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                runCatching {
                    when (kind) {
                        ExportKind.PNG -> Exporters.exportPng(MapLayoutEngine.layout(sheet), theme, sheet.structure, 2f)
                        ExportKind.JPEG -> Exporters.exportJpeg(MapLayoutEngine.layout(sheet), theme, sheet.structure, 2f)
                        ExportKind.SVG -> Exporters.exportSvg(MapLayoutEngine.layout(sheet), theme, sheet.structure).encodeToByteArray()
                        ExportKind.PDF -> Exporters.exportPdf(MapLayoutEngine.layout(sheet), theme, sheet.structure, 2f)
                        ExportKind.MARKDOWN -> TextCodec.exportMarkdown(sheet).encodeToByteArray()
                        ExportKind.OPML -> TextCodec.exportOpml(sheet).encodeToByteArray()
                        ExportKind.FREEMIND -> TextCodec.exportFreeMind(sheet).encodeToByteArray()
                        ExportKind.XMIND -> XmindCodec.export(doc)
                    }
                }
            }
            res.onSuccess { bytes ->
                g.exportFile(
                    fileName,
                    kind.mime,
                    bytes,
                    onDone = { ok, path ->
                        if (ok) {
                            state.noteExported(kind.ext)
                            state.noteLastDir(path)
                        }
                        val outName = path?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() } ?: fileName
                        state.toast(if (ok) L("已导出 {0}：{1}", kind.label, outName) else L("已取消导出"))
                    },
                    onError = { msg -> state.toast(L("导出失败：{0}", msg)) }
                )
            }.onFailure { t ->
                state.toast(L("导出失败：{0}", describeError(t)))
            }
        }
    }

    /** Ctrl+Shift+E: repeat the last export format (falls back to PNG on first use). */
    fun exportLast() {
        val kind = ExportKind.byExt(state.lastExportExt) ?: ExportKind.PNG
        export(kind)
    }

    // ------------------------------------------------------------------ global shortcuts (desktop window level)

    fun handleKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        if (state.showShortcuts) {
            if (e.key == Key.Escape) { state.showShortcuts = false; return true }
            return false
        }
        if (showUnsaved || showRename || pendingRecovery != null || state.showLanguage) return false
        if (state.showTemplates || state.showAbout) return false
        val ctrl = e.isCtrlPressed
        val shift = e.isShiftPressed
        val alt = e.isAltPressed
        // Global chrome toggle works on both home and editor, even while a field has focus.
        if (ctrl && shift && e.key == Key.D) { state.toggleChromeTheme(); return true }
        if (state.screen == Screen.HOME) {
            return when {
                ctrl && e.key == Key.N -> { newBlank(); true }
                ctrl && e.key == Key.O -> { open(); true }
                (shift && e.key == Key.Slash) || e.key == Key.F1 -> { state.showShortcuts = true; true }
                else -> false
            }
        }
        // File / search / chrome shortcuts work even while a field on the editor page has focus.
        if (ctrl && e.key == Key.S) { doSave(); return true }
        if (ctrl && e.key == Key.O) { open(); return true }
        if (ctrl && e.key == Key.N) { newBlank(); return true }
        if (ctrl && e.key == Key.F) { state.requestSearchFocus(); return true }
        if (ctrl && shift && e.key == Key.E) { exportLast(); return true }
        if (e.key == Key.F3) { state.requestSearchStep(!shift); return true }
        if (state.editingId != null || state.inputFocusCount > 0) return false
        return when {
            (shift && e.key == Key.Slash) || e.key == Key.F1 -> { state.showShortcuts = true; true }
            ctrl && alt && e.key == Key.One -> { state.toggleOutlinePanel(); true }
            ctrl && alt && e.key == Key.Two -> { state.toggleInspectorPanel(); true }
            ctrl && e.key == Key.Equals -> { state.zoomInToken++; true }
            ctrl && e.key == Key.Minus -> { state.zoomOutToken++; true }
            ctrl && e.key == Key.Zero -> { state.zoomResetToken++; true }
            ctrl && e.key == Key.One -> { state.requestFit(); true }
            ctrl && !alt && e.key == Key.Two -> { state.requestFitSelected(); true }
            alt && e.key == Key.DirectionLeft -> { state.viewportBackToken++; true }
            alt && e.key == Key.DirectionRight -> { state.viewportForwardToken++; true }
            alt && e.key == Key.One -> { state.toggleOutlinePanel(); true }
            alt && e.key == Key.Two -> { state.toggleInspectorPanel(); true }
            ctrl && e.key == Key.Z && shift -> { state.redo(); true }
            ctrl && e.key == Key.Z -> { state.undo(); true }
            ctrl && e.key == Key.Y -> { state.redo(); true }
            e.key == Key.F9 -> { state.toggleFocusMode(); true }
            e.key == Key.F -> { state.requestFocusSelected(); true }
            e.key == Key.F2 -> { state.startEdit(); true }
            e.key == Key.Tab -> { state.addChild(); true }
            e.key == Key.Enter && !ctrl -> { state.addSibling(); true }
            e.key == Key.Delete || e.key == Key.Backspace -> { state.deleteSelected(); true }
            e.key == Key.Escape -> {
                when {
                    state.searchQuery.isNotEmpty() -> state.searchQuery = ""
                    state.exitFocusModeIfActive() -> Unit
                    else -> state.select(null)
                }
                true
            }
            else -> false
        }
    }

    private fun describeError(t: Throwable): String = when (t) {
        is OutOfMemoryError -> L("图片过大，内存不足（请缩小导图后重试）")
        is IllegalArgumentException -> t.message?.takeIf { it.isNotBlank() } ?: L("文件格式不受支持或已损坏")
        else -> t.message?.takeIf { it.isNotBlank() && it.any { c -> c.code > 127 } }
            ?: L("操作失败，文件格式可能不受支持或已损坏")
    }

    companion object {
        val OPEN_EXTENSIONS = listOf("hmm", "hmind", "xmind", "md", "markdown", "txt", "opml", "mm", "json")
    }
}