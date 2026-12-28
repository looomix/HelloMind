package com.hellomind.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.hellomind.app.io.DocCodec
import com.hellomind.app.io.Exporters
import com.hellomind.app.io.TextCodec
import com.hellomind.app.io.XmindCodec
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.platform.rememberFileGate
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.Screen
import com.hellomind.app.ui.AboutDialog
import com.hellomind.app.ui.EditorScreen
import com.hellomind.app.ui.HelloMindTheme
import com.hellomind.app.ui.HomeScreen
import com.hellomind.app.ui.RenameDialog
import com.hellomind.app.ui.TemplatePickerDialog

enum class ExportKind(val label: String, val ext: String, val mime: String) {
    PNG("PNG 图片", "png", "image/png"),
    SVG("SVG 矢量图", "svg", "image/svg+xml"),
    PDF("PDF 文档", "pdf", "application/pdf"),
    MARKDOWN("Markdown 大纲", "md", "text/markdown"),
    OPML("OPML 大纲", "opml", "text/x-opml"),
    FREEMIND("FreeMind", "mm", "application/x-freemind"),
    XMIND("Xmind 工作簿", "xmind", "application/vnd.xmind.workbook")
}

@Composable
fun App(launchMode: String? = null) {
    val state = remember { EditorState() }
    val gate = rememberFileGate()
    var showRename by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        when (launchMode) {
            "--demo" -> {
                val t = com.hellomind.app.model.Templates.byId("welcome") ?: com.hellomind.app.model.Templates.all.first()
                state.fromTemplate(t)
            }
            "--templates" -> state.showTemplates = true
            "--about" -> state.showAbout = true
        }
    }

    fun doSave() {
        try {
            val bytes = DocCodec.writeHmm(state.doc)
            val name = state.fileName ?: state.suggestedHmmName()
            gate.saveFile(name, bytes) { ok ->
                if (ok) state.markSaved(name) else state.toast("已取消保存")
            }
        } catch (t: Throwable) {
            state.toast("保存失败：${t.message ?: "未知错误"}")
        }
    }

    fun doOpen() {
        gate.openFile(listOf("hmm", "xmind", "md", "markdown", "txt", "opml", "mm", "json")) { name, bytes ->
            val doc = runCatching { DocCodec.parseAny(name, bytes) }.getOrNull()
            if (doc == null || doc.sheets.isEmpty()) {
                state.toast("无法识别该文件：$name")
            } else {
                state.openDoc(name, doc)
            }
        }
    }

    fun doExport(kind: ExportKind) {
        val sheet = state.sheet
        val theme = state.theme
        val fileName = DocCodec.sanitizeFileName(sheet.title.ifBlank { "未命名导图" }) + "." + kind.ext
        try {
            val bytes: ByteArray = when (kind) {
                ExportKind.PNG -> Exporters.exportPng(MapLayoutEngine.layout(sheet), theme, sheet.structure, 2f)
                ExportKind.SVG -> Exporters.exportSvg(MapLayoutEngine.layout(sheet), theme, sheet.structure).encodeToByteArray()
                ExportKind.PDF -> Exporters.exportPdf(MapLayoutEngine.layout(sheet), theme, sheet.structure, 2f)
                ExportKind.MARKDOWN -> TextCodec.exportMarkdown(sheet).encodeToByteArray()
                ExportKind.OPML -> TextCodec.exportOpml(sheet).encodeToByteArray()
                ExportKind.FREEMIND -> TextCodec.exportFreeMind(sheet).encodeToByteArray()
                ExportKind.XMIND -> XmindCodec.export(state.doc)
            }
            gate.exportFile(fileName, kind.mime, bytes) { ok ->
                state.toast(if (ok) "已导出 ${kind.label}：$fileName" else "已取消导出")
            }
        } catch (t: Throwable) {
            state.toast("导出失败：${t.message ?: "未知错误"}")
        }
    }

    val darkChrome = state.screen == Screen.EDITOR && state.sheet.let { com.hellomind.app.model.Themes.byId(it.themeId).dark }
    HelloMindTheme(dark = darkChrome) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when (state.screen) {
                Screen.HOME -> HomeScreen(
                    state = state,
                    onNew = { state.newBlank() },
                    onOpen = { doOpen() },
                    onImport = { doOpen() }
                )
                Screen.EDITOR -> EditorScreen(
                    state = state,
                    onHome = { state.screen = Screen.HOME },
                    onNew = { state.newBlank() },
                    onOpen = { doOpen() },
                    onSave = { doSave() },
                    onImport = { doOpen() },
                    onRename = { showRename = true },
                    onExport = { kind -> doExport(kind) }
                )
            }
            TemplatePickerDialog(state)
            AboutDialog(state)
            if (showRename) RenameDialog(state) { showRename = false }
        }
    }
}
