package com.hellomind.app

import com.hellomind.app.i18n.L

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.io.DocCodec
import com.hellomind.app.model.Themes
import com.hellomind.app.platform.AppStorage
import com.hellomind.app.platform.PlatformBackHandler
import com.hellomind.app.platform.FileGateHost
import com.hellomind.app.platform.platformName
import com.hellomind.app.platform.rememberFileGate
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.Screen
import com.hellomind.app.ui.AboutDialog
import com.hellomind.app.ui.Brand
import com.hellomind.app.ui.EditorScreen
import com.hellomind.app.ui.HelloMindTheme
import com.hellomind.app.ui.HomeScreen
import com.hellomind.app.ui.LanguageDialog
import com.hellomind.app.ui.LocalEditorState
import com.hellomind.app.ui.RecoveryDialog
import com.hellomind.app.ui.RenameDialog
import com.hellomind.app.ui.ShortcutsDialog
import com.hellomind.app.ui.TemplatePickerDialog
import com.hellomind.app.ui.UnsavedChangesDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

enum class ExportKind(val labelKey: String, val ext: String, val mime: String, val groupKey: String) {
    PNG("PNG 图片", "png", "image/png", "图片"),
    JPEG("JPEG 图片", "jpg", "image/jpeg", "图片"),
    SVG("SVG 矢量图", "svg", "image/svg+xml", "图片"),
    PDF("PDF 文档", "pdf", "application/pdf", "文档"),
    MARKDOWN("Markdown 大纲", "md", "text/markdown", "文档"),
    OPML("OPML 大纲", "opml", "text/x-opml", "文档"),
    FREEMIND("FreeMind", "mm", "application/x-freemind", "文档"),
    XMIND("Xmind 工作簿", "xmind", "application/vnd.xmind.workbook", "思维导图");

    val label: String get() = L(labelKey)
    val group: String get() = L(groupKey)

    companion object {
        fun byExt(ext: String?): ExportKind? =
            if (ext == null) null else entries.firstOrNull { it.ext.equals(ext, ignoreCase = true) }
    }
}

@Composable
fun App(launchMode: String? = null, externalController: AppController? = null) {
    val scope = rememberCoroutineScope()
    val gate = rememberFileGate()
    val controller = externalController ?: remember { AppController(EditorState(), scope) }
    controller.gate = gate
    val state = controller.state

    LaunchedEffect(controller) { controller.onStart(launchMode) }

    // Crash-recovery snapshot: throttled write while there are unsaved edits.
    LaunchedEffect(controller) {
        snapshotFlow { if (state.dirty) state.doc else null }
            .collectLatest { doc ->
                if (doc != null) {
                    delay(700)
                    withContext(Dispatchers.Default) {
                        runCatching { AppStorage.writeSnapshot(DocCodec.encodeToString(doc)) }
                    }
                }
            }
    }

    val showRename = controller.showRename
    val darkChrome = state.effectiveDarkChrome()
    HelloMindTheme(dark = darkChrome) {
        CompositionLocalProvider(LocalEditorState provides state) {
            val rootModifier = if (platformName() == "Android") {
                Modifier.fillMaxSize().safeDrawingPadding()
            } else {
                Modifier.fillMaxSize()
            }
            Box(rootModifier.background(MaterialTheme.colorScheme.background)) {
                when (state.screen) {
                    Screen.HOME -> HomeScreen(
                        state = state,
                        onNew = { controller.newBlank() },
                        onOpen = { controller.open() },
                        onImport = { controller.open() },
                        onTemplate = { controller.applyTemplate(it) },
                        onRecent = { controller.openRecent(it) }
                    )
                    Screen.EDITOR -> EditorScreen(
                        state = state,
                        onHome = { controller.goHome() },
                        onNew = { controller.newBlank() },
                        onOpen = { controller.open() },
                        onSave = { controller.doSave() },
                        onImport = { controller.open() },
                        onRename = { state.commitEdit(); controller.showRename = true },
                        onExport = { kind -> controller.export(kind) }
                    )
                }
                TemplatePickerDialog(state, onPick = { controller.applyTemplate(it) })
                AboutDialog(state)
                ShortcutsDialog(state)
                LanguageDialog(state)
                if (showRename) RenameDialog(state) { controller.showRename = false }
                UnsavedChangesDialog(controller)
                RecoveryDialog(controller)
                FileGateHost(gate)

                // Toast host lives above both screens so messages from home actions
                // (open/import failures, copied links) are visible too.
                val toastMsg = state.toast
                if (toastMsg != null) {
                    val actionLabel = state.toastActionLabel
                    LaunchedEffect(toastMsg, actionLabel, state.toastDurationMs) {
                        delay(state.toastDurationMs)
                        if (state.toast == toastMsg) state.clearToast()
                    }
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(Brand.Ink.copy(alpha = 0.94f))
                                .padding(start = 16.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(toastMsg, color = Color.White, fontSize = 12.5.sp)
                            if (actionLabel != null) {
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable {
                                            val action = state.toastAction
                                            state.clearToast()
                                            action?.invoke()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(actionLabel, color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            PlatformBackHandler(
                enabled = state.screen == Screen.EDITOR || state.showTemplates || state.showAbout ||
                    state.showShortcuts || state.showLanguage || showRename || controller.showUnsaved || controller.pendingRecovery != null
            ) {
                when {
                    controller.showUnsaved -> controller.cancelUnsaved()
                    // Recovery must be decided by its two explicit buttons, never by system Back.
                    controller.pendingRecovery != null -> Unit
                    showRename -> controller.showRename = false
                    state.showLanguage -> state.showLanguage = false
                    state.showShortcuts -> state.showShortcuts = false
                    state.showTemplates -> state.showTemplates = false
                    state.showAbout -> state.showAbout = false
                    state.editingId != null -> state.cancelEdit()
                    state.screen == Screen.EDITOR -> controller.goHome()
                }
            }
        }
    }
}