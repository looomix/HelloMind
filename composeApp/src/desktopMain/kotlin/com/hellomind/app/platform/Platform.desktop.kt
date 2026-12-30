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
import java.awt.Desktop
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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

actual fun platformName(): String {
    val os = System.getProperty("os.name")?.lowercase() ?: ""
    return when {
        os.contains("win") -> "Windows"
        os.contains("mac") -> "macOS"
        else -> "Linux"
    }
}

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

actual fun readLocalFile(path: String): ByteArray? =
    runCatching { File(path).takeIf { it.isFile }?.readBytes() }.getOrNull()

actual fun openUrl(url: String): Boolean {
    return runCatching {
        if (!Desktop.isDesktopSupported()) return false
        val desktop = Desktop.getDesktop()
        when {
            url.startsWith("mailto:", ignoreCase = true) -> {
                if (!desktop.isSupported(Desktop.Action.MAIL)) return false
                desktop.mail(URI(url))
            }
            else -> {
                if (!desktop.isSupported(Desktop.Action.BROWSE)) return false
                desktop.browse(URI(url))
            }
        }
        true
    }.getOrDefault(false)
}

actual object AppStorage {
    private val dir: File get() = File(System.getProperty("user.home") ?: ".", ".hellomind").apply { mkdirs() }
    private val file: File get() = File(dir, "recovery.json")

    actual fun readSnapshot(): String? {
        val f = file
        if (!f.isFile) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    actual fun writeSnapshot(json: String) {
        val d = dir
        val tmp = File(d, "recovery.json.tmp")
        tmp.writeText(json)
        runCatching { Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
            .onFailure { runCatching { tmp.copyTo(file, overwrite = true); tmp.delete() } }
    }

    actual fun clearSnapshot() {
        runCatching { file.delete() }
        runCatching { File(dir, "recovery.json.tmp").delete() }
    }

    actual fun quarantineSnapshot() = quarantine(file)

    private val prefsFile: File get() = File(dir, "prefs.json")

    actual fun readPrefs(): String? {
        val f = prefsFile
        if (!f.isFile) return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    actual fun writePrefs(json: String) {
        runCatching {
            val d = dir
            val tmp = File(d, "prefs.json.tmp")
            tmp.writeText(json)
            runCatching { Files.move(tmp.toPath(), prefsFile.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                .onFailure { runCatching { tmp.copyTo(prefsFile, overwrite = true); tmp.delete() } }
        }
    }

    actual fun quarantinePrefs() = quarantine(prefsFile)

    private fun quarantine(source: File) {
        runCatching {
            if (!source.isFile) return@runCatching
            val target = File(source.parentFile, "${source.name}.corrupt.${nowMillis()}")
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

actual fun formatClock(millis: Long): String =
    runCatching { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(millis)) }
        .getOrDefault("")

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop has no system back button; keyboard shortcuts and the window close button cover navigation.
}

