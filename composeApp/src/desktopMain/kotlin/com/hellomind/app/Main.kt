package com.hellomind.app

import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main(args: Array<String>) = application {
    val windowState = rememberWindowState(
        width = 1360.dp,
        height = 800.dp,
        position = WindowPosition(Alignment.Center)
    )
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "HelloMind — 思维导图",
        icon = painterResource("icon.png")
    ) {
        App(launchMode = args.firstOrNull { it.startsWith("--") })
    }
}
