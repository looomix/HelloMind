package com.hellomind.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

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
    val img = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    return img.encodeToData(EncodedImageFormat.PNG)?.bytes ?: ByteArray(0)
}

actual fun encodeJpeg(bitmap: ImageBitmap, quality: Int): ByteArray {
    val img = Image.makeFromBitmap(bitmap.asSkiaBitmap())
    return img.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes ?: ByteArray(0)
}

actual fun makeTextMeasurer(): TextMeasurer =
    TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)

actual fun platformName(): String = "Windows"

actual fun nowMillis(): Long = System.currentTimeMillis()

@Composable
actual fun rememberFileGate(): FileGate {
    return remember {
        object : FileGate {
            override fun openFile(extensions: List<String>, onResult: (name: String, bytes: ByteArray) -> Unit) {
                val fc = JFileChooser()
                fc.dialogTitle = "打开文件"
                fc.fileSelectionMode = JFileChooser.FILES_ONLY
                if (!extensions.contains("*")) {
                    fc.fileFilter = FileNameExtensionFilter(
                        "HelloMind 支持的文件 (" + extensions.joinToString(" ") { "*.$it" } + ")",
                        *extensions.toTypedArray()
                    )
                }
                if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    val f = fc.selectedFile
                    runCatching { onResult(f.name, f.readBytes()) }
                }
            }

            override fun saveFile(suggestedName: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
                val fc = JFileChooser()
                fc.dialogTitle = "保存"
                fc.selectedFile = File(suggestedName)
                if (fc.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                    var f = fc.selectedFile
                    val ext = suggestedName.substringAfterLast('.', "")
                    if (ext.isNotEmpty() && !f.name.lowercase().endsWith("." + ext.lowercase())) {
                        f = File(f.parentFile, f.name + "." + ext)
                    }
                    val ok = runCatching { f.writeBytes(bytes); true }.getOrDefault(false)
                    onDone(ok)
                } else {
                    onDone(false)
                }
            }

            override fun exportFile(suggestedName: String, mime: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
                saveFile(suggestedName, bytes, onDone)
            }
        }
    }
}
