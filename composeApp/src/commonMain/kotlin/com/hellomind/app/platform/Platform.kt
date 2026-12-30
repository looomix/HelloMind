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

/** Best matching HelloMind UI language id for the current system locale. */
expect fun systemLanguageId(): String

expect fun nowMillis(): Long

/** Open an external URL (https / mailto). Returns false when the platform could not handle it. */
expect fun openUrl(url: String): Boolean

/** App-private local storage used for the crash-recovery snapshot and UI preferences. */
expect object AppStorage {
    fun readSnapshot(): String?
    fun writeSnapshot(json: String)
    fun clearSnapshot()
    fun quarantineSnapshot()
    fun readPrefs(): String?
    fun writePrefs(json: String)
    fun quarantinePrefs()
}

/** Format an epoch-millis timestamp as local wall-clock "HH:mm" (for the saved-status pill). */
expect fun formatClock(millis: Long): String

/**
 * File dialogs / document providers (desktop: in-app branded Compose picker, Android: Storage Access Framework).
 * Contract: onDone(true, path) = saved (path is null on Android), onDone(false, null) = cancelled,
 * onError(msg) = failed (not followed by onDone).
 */
interface FileGate {
    fun openFile(
        extensions: List<String>,
        onResult: (name: String, bytes: ByteArray, path: String?) -> Unit,
        onError: (String) -> Unit = {}
    )
    fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        onDone: (Boolean, String?) -> Unit = { _, _ -> },
        onError: (String) -> Unit = {}
    )
    fun exportFile(
        suggestedName: String,
        mime: String,
        bytes: ByteArray,
        onDone: (Boolean, String?) -> Unit = { _, _ -> },
        onError: (String) -> Unit = {}
    )
}

/** Read a local file by absolute path (desktop) so recent-file cards can reopen it directly. */
expect fun readLocalFile(path: String): ByteArray?

@Composable
expect fun rememberFileGate(): FileGate

/** Renders the platform's file picker UI above the app (desktop: in-app Compose dialog; Android: no-op). */
@Composable
expect fun FileGateHost(gate: FileGate)

/** Android: intercepts the system back button. Desktop: no-op. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)