package com.hellomind.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextMeasurer

/** Minimal zip container abstraction (java.util.zip on both JVM desktop and Android). */
expect object ZipCodec {
    fun zip(entries: Map<String, ByteArray>): ByteArray
    fun unzip(bytes: ByteArray): Map<String, ByteArray>
}

expect fun encodePng(bitmap: ImageBitmap): ByteArray
expect fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray
expect fun makeTextMeasurer(): TextMeasurer
expect fun platformName(): String
expect fun nowMillis(): Long

/** File dialogs / document providers (desktop: JFileChooser, Android: Storage Access Framework). */
interface FileGate {
    fun openFile(extensions: List<String>, onResult: (name: String, bytes: ByteArray) -> Unit)
    fun saveFile(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit = {})
    fun exportFile(suggestedName: String, mime: String, bytes: ByteArray, onDone: (Boolean) -> Unit = {})
}

@Composable
expect fun rememberFileGate(): FileGate
