package com.hellomind.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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

actual fun nowMillis(): Long = System.currentTimeMillis()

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

@Composable
actual fun rememberFileGate(): FileGate {
    val context = LocalContext.current
    var pendingOpen by remember { mutableStateOf<((String, ByteArray) -> Unit)?>(null) }
    var pendingSave by remember { mutableStateOf<Pair<ByteArray, (Boolean) -> Unit>?>(null) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = pendingOpen
        pendingOpen = null
        if (uri != null && cb != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                val name = displayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                cb(name, bytes)
            }
        }
    }
    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val p = pendingSave
        pendingSave = null
        if (p != null) {
            val ok = if (uri == null) false else runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(p.first) }
                true
            }.getOrDefault(false)
            p.second(ok)
        }
    }

    return remember(openLauncher, createLauncher) {
        object : FileGate {
            override fun openFile(extensions: List<String>, onResult: (String, ByteArray) -> Unit) {
                pendingOpen = onResult
                openLauncher.launch(arrayOf("*/*"))
            }

            override fun saveFile(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
                pendingSave = bytes to onDone
                createLauncher.launch(suggestedName)
            }

            override fun exportFile(suggestedName: String, mime: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
                saveFile(suggestedName, bytes, onDone)
            }
        }
    }
}
