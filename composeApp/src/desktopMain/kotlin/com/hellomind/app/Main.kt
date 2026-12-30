package com.hellomind.app

import com.hellomind.app.i18n.L

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.dnd.DropTargetListener
import java.io.File

private fun windowTitle(state: EditorState): String {
    if (state.screen != Screen.EDITOR) return L("HelloMind — 思维导图")
    val name = state.fileName ?: state.sheet.title.ifBlank { L("未命名导图") }
    return "HelloMind — $name${if (state.dirty) " *" else ""}"
}

fun main(args: Array<String>) = application {
    val state = remember { EditorState() }
    val scope = rememberCoroutineScope()
    val controller = remember {
        AppController(state, scope).also { c -> c.onExit = { exitApplication() } }
    }
    val startupFile = remember {
        args.asSequence()
            .filterNot { it.startsWith("--") }
            .map { it.trim().trim('"') }
            .firstOrNull { it.isNotBlank() }
    }
    val windowState = rememberWindowState(
        width = 1360.dp,
        height = 800.dp,
        position = WindowPosition(Alignment.Center)
    )
    Window(
        onCloseRequest = { controller.requestClose() },
        state = windowState,
        title = windowTitle(state),
        icon = painterResource("icon.png"),
        onPreviewKeyEvent = { e -> controller.handleKey(e) }
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(920, 620)
            // Double-click / "Open with HelloMind" launches the exe with the file path as an argument.
            val path = startupFile ?: return@LaunchedEffect
            val file = File(path)
            if (!file.isFile || file.extension.lowercase() !in AppController.OPEN_EXTENSIONS) return@LaunchedEffect
            val res = withContext(Dispatchers.IO) { runCatching { file.name to file.readBytes() } }
            res.onSuccess { (name, bytes) -> controller.openExternal(name, bytes, file.absolutePath) }
                .onFailure { controller.state.toast(L("无法打开文件：{0}", it.message ?: L("未知错误"))) }
        }
        // Drag a .hmm / .xmind / .md / .opml / .mm file onto the window to open it directly.
        DisposableEffect(window, controller) {
            fun filesOf(transferable: Transferable?): List<File> {
                if (transferable == null || !transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return emptyList()
                return runCatching {
                    @Suppress("UNCHECKED_CAST")
                    (transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<File>)
                }.getOrDefault(emptyList())
            }
            fun supported(file: File): Boolean =
                file.isFile && file.extension.lowercase() in AppController.OPEN_EXTENSIONS
            val listener = object : DropTargetListener {
                override fun dragEnter(dtde: DropTargetDragEvent) {
                    if (filesOf(dtde.transferable).any(::supported)) dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    else dtde.rejectDrag()
                }
                override fun dragOver(dtde: DropTargetDragEvent) {
                    if (filesOf(dtde.transferable).any(::supported)) dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    else dtde.rejectDrag()
                }
                override fun dropActionChanged(dtde: DropTargetDragEvent) {}
                override fun dragExit(dte: DropTargetEvent) {}
                override fun drop(dtde: DropTargetDropEvent) {
                    val file = filesOf(dtde.transferable).firstOrNull(::supported)
                    if (file == null) {
                        dtde.dropComplete(false)
                        return
                    }
                    dtde.acceptDrop(DnDConstants.ACTION_COPY)
                    dtde.dropComplete(true)
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { runCatching { file.name to file.readBytes() } }
                        res.onSuccess { (name, bytes) -> controller.openExternal(name, bytes, file.absolutePath) }
                            .onFailure { controller.state.toast(L("无法读取拖入的文件：{0}", it.message ?: L("未知错误"))) }
                    }
                }
            }
            val target = DropTarget(window, DnDConstants.ACTION_COPY, listener, true)
            window.dropTarget = target
            onDispose {
                target.isActive = false
                window.dropTarget = null
            }
        }
        App(launchMode = startupFile?.let { "--open" }, externalController = controller)
    }
}