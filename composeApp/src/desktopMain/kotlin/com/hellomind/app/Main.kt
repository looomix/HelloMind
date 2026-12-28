package com.hellomind.app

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
import java.awt.Dimension

private fun windowTitle(state: EditorState): String {
    if (state.screen != Screen.EDITOR) return "HelloMind — 思维导图"
    val name = state.fileName ?: state.sheet.title.ifBlank { "未命名导图" }
    return "HelloMind — $name${if (state.dirty) " *" else ""}"
}

fun main(args: Array<String>) = application {
    val state = remember { EditorState() }
    val scope = rememberCoroutineScope()
    val controller = remember {
        AppController(state, scope).also { c -> c.onExit = { exitApplication() } }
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
        LaunchedEffect(Unit) { window.minimumSize = Dimension(920, 620) }
        App(launchMode = args.firstOrNull { it.startsWith("--") }, externalController = controller)
    }
}
