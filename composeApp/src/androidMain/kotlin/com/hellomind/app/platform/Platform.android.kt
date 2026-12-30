package com.hellomind.app.platform

import com.hellomind.app.i18n.L

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Set once in MainActivity.onCreate; used for text measurement before any Compose scope exists. */
object AndroidContext {
    lateinit var app: Context
}

actual object ZipCodec {
    actual fun zip(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    actual fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                while (true) {
                    val n = z.read(tmp)
                    if (n <= 0) break
                    buf.write(tmp, 0, n)
                }
                out[e.name] = buf.toByteArray()
            }
        }
        return out
    }
}

actual fun encodePng(bitmap: ImageBitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

actual fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)
    return out.toByteArray()
}

actual fun makeTextMeasurer(): TextMeasurer =
    TextMeasurer(createFontFamilyResolver(AndroidContext.app), Density(1f), LayoutDirection.Ltr)

actual fun platformName(): String = "Android"

actual fun systemLanguageId(): String {
    val locale = java.util.Locale.getDefault()
    val lang = locale.language.lowercase()
    val country = locale.country.uppercase()
    return when (lang) {
        "zh" -> if (country in setOf("TW", "HK", "MO")) "zh-TW" else "zh-CN"
        "ko" -> "ko"
        "ja" -> "ja"
        "ru" -> "ru"
        "de" -> "de"
        "fr" -> "fr"
        "es" -> "es"
        "ar" -> "ar"
        else -> "en"
    }
}

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun readLocalFile(path: String): ByteArray? = null

actual fun openUrl(url: String): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AndroidContext.app.startActivity(intent)
        true
    }.getOrDefault(false)
}

actual object AppStorage {
    private val file: File get() = File(AndroidContext.app.filesDir, "recovery.json")

    actual fun readSnapshot(): String? {
        val f = file
        if (!f.isFile) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    actual fun writeSnapshot(json: String) {
        val f = file
        val tmp = File(f.parentFile, "recovery.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(f)) {
            runCatching { tmp.copyTo(f, overwrite = true) }
            runCatching { tmp.delete() }
        }
    }

    actual fun clearSnapshot() {
        runCatching { file.delete() }
        runCatching { File(AndroidContext.app.filesDir, "recovery.json.tmp").delete() }
    }

    actual fun quarantineSnapshot() = quarantine(file)

    private val prefsFile: File get() = File(AndroidContext.app.filesDir, "prefs.json")

    actual fun readPrefs(): String? {
        val f = prefsFile
        if (!f.isFile) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    actual fun writePrefs(json: String) {
        runCatching {
            val f = prefsFile
            val tmp = File(f.parentFile, "prefs.json.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(f)) {
                runCatching { tmp.copyTo(f, overwrite = true) }
                runCatching { tmp.delete() }
            }
        }
    }

    actual fun quarantinePrefs() = quarantine(prefsFile)

    private fun quarantine(source: File) {
        runCatching {
            if (!source.isFile) return@runCatching
            val target = File(source.parentFile, "${source.name}.corrupt.${nowMillis()}")
            if (!source.renameTo(target)) source.copyTo(target, overwrite = true)
            source.delete()
        }
    }
}

actual fun formatClock(millis: Long): String =
    runCatching { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(millis)) }
        .getOrDefault("")

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

private fun displayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) c.getString(idx) else null
            } else null
        }
    }.getOrNull()
}

private fun mimeOf(ext: String): String = when (ext.lowercase()) {
    "hmm", "hmind" -> "application/octet-stream"
    "xmind" -> "application/octet-stream"
    "md", "markdown" -> "text/markdown"
    "txt" -> "text/plain"
    "opml" -> "text/x-opml"
    "mm" -> "application/x-freemind"
    "json" -> "application/json"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "svg" -> "image/svg+xml"
    "pdf" -> "application/pdf"
    else -> "*/*"
}

private class PendingOpen(
    val onResult: (String, ByteArray) -> Unit,
    val onError: (String) -> Unit
)

private class PendingSave(
    val bytes: ByteArray,
    val onDone: (Boolean, String?) -> Unit,
    val onError: (String) -> Unit
)

@Composable
actual fun FileGateHost(gate: FileGate) {
    // Android uses the system Storage Access Framework picker.
}

@Composable
actual fun rememberFileGate(): FileGate {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val main = remember { Handler(Looper.getMainLooper()) }
    var pendingOpen by remember { mutableStateOf<PendingOpen?>(null) }
    var pendingSave by remember { mutableStateOf<PendingSave?>(null) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val p = pendingOpen
        pendingOpen = null
        if (p == null) return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException(L("无法打开所选文件"))
                    val name = displayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                    name to bytes
                }
            }
            main.post {
                res.onSuccess { (name, bytes) -> p.onResult(name, bytes) }
                    .onFailure { t -> p.onError(L("读取文件失败：{0}", t.message ?: L("未知错误"))) }
            }
        }
    }

    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val p = pendingSave
        pendingSave = null
        if (p == null) return@rememberLauncherForActivityResult
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) {
            p.onDone(false, null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val err = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException(L("无法写入目标文件"))
                    out.use { it.write(p.bytes) }
                }.exceptionOrNull()
            }
            main.post {
                if (err == null) p.onDone(true, null) else p.onError(L("保存失败：{0}", err.message ?: L("无法写入文件")))
            }
        }
    }

    return remember(openLauncher, createLauncher, scope) {
        object : FileGate {
            override fun openFile(
                extensions: List<String>,
                onResult: (name: String, bytes: ByteArray, path: String?) -> Unit,
                onError: (String) -> Unit
            ) {
                if (pendingOpen != null || pendingSave != null) {
                    onError(L("请先完成当前的文件操作"))
                    return
                }
                pendingOpen = PendingOpen({ name, bytes -> onResult(name, bytes, null) }, onError)
                val types = extensions.map { mimeOf(it) }.distinct().toTypedArray()
                openLauncher.launch(types.ifEmpty { arrayOf("*/*") })
            }

            override fun saveFile(
                suggestedName: String,
                bytes: ByteArray,
                onDone: (Boolean, String?) -> Unit,
                onError: (String) -> Unit
            ) {
                if (pendingOpen != null || pendingSave != null) {
                    onError(L("请先完成当前的文件操作"))
                    return
                }
                pendingSave = PendingSave(bytes, onDone, onError)
                val mime = mimeOf(suggestedName.substringAfterLast('.', ""))
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = mime
                    putExtra(Intent.EXTRA_TITLE, suggestedName)
                }
                runCatching { createLauncher.launch(intent) }.onFailure { t ->
                    pendingSave = null
                    onError(L("无法打开系统保存面板：{0}", t.message ?: L("未知错误")))
                }
            }

            override fun exportFile(
                suggestedName: String,
                mime: String,
                bytes: ByteArray,
                onDone: (Boolean, String?) -> Unit,
                onError: (String) -> Unit
            ) {
                saveFile(suggestedName, bytes, onDone, onError)
            }
        }
    }
}