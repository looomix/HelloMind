package com.hellomind.app.io

import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.Topic
import com.hellomind.app.platform.ZipCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class HmMeta(
    val app: String = "HelloMind",
    val format: Int = 1,
    val generator: String = "HelloMind"
)

object DocCodec {
    const val EXTENSION = "hmm"
    const val DOC_ENTRY = "document.json"
    const val META_ENTRY = "meta.json"

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        classDiscriminator = "type"
    }

    val prettyJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encodeToString(doc: MindMapDoc): String = json.encodeToString(MindMapDoc.serializer(), doc)

    fun decodeFromString(text: String): MindMapDoc = try {
        json.decodeFromString(MindMapDoc.serializer(), text)
    } catch (t: Throwable) {
        throw IllegalArgumentException("文件内容不是有效的 HelloMind 文档（格式错误或已损坏）", t)
    }

    /** Serialize to the `.hmm` zip container. */
    fun writeHmm(doc: MindMapDoc): ByteArray {
        val docBytes = encodeToString(doc).encodeToByteArray()
        val meta = buildJsonObject {
            put("app", "HelloMind")
            put("format", 1)
            put("title", doc.sheets.firstOrNull()?.title ?: "HelloMind")
        }
        return ZipCodec.zip(
            linkedMapOf(
                DOC_ENTRY to docBytes,
                META_ENTRY to meta.toString().encodeToByteArray()
            )
        )
    }

    fun readHmm(bytes: ByteArray): MindMapDoc {
        // Allow plain JSON files saved with the .hmm extension as well
        if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            val entries = try {
                ZipCodec.unzip(bytes)
            } catch (t: Throwable) {
                throw IllegalArgumentException("无效的 .hmm 文件：压缩包已损坏", t)
            }
            val doc = entries[DOC_ENTRY] ?: entries.entries.firstOrNull { it.key.endsWith(".json") && it.key != META_ENTRY }?.value
                ?: throw IllegalArgumentException("无效的 .hmm 文件：缺少 document.json")
            return decodeFromString(doc.decodeToString())
        }
        val text = bytes.decodeToString()
        if (text.trimStart().startsWith("{")) return decodeFromString(text)
        throw IllegalArgumentException("无法识别的 .hmm 文件内容")
    }

    fun isHmm(bytes: ByteArray): Boolean = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    /** Detect a document by file name and content. Returns null when the format is unsupported. */
    fun parseAny(name: String, bytes: ByteArray): MindMapDoc? {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".hmm") || lower.endsWith(".hmind") -> readHmm(bytes)
            lower.endsWith(".xmind") -> XmindCodec.importChecked(bytes)
            lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt") -> {
                val sheet = TextCodec.importMarkdown(bytes.decodeToString(), name.substringBeforeLast('.'))
                MindMapDoc(sheets = listOf(sheet))
            }
            lower.endsWith(".opml") -> {
                val sheet = TextCodec.importOpml(bytes.decodeToString(), name.substringBeforeLast('.'))
                MindMapDoc(sheets = listOf(sheet))
            }
            lower.endsWith(".mm") -> {
                val sheet = TextCodec.importFreeMind(bytes.decodeToString(), name.substringBeforeLast('.'))
                MindMapDoc(sheets = listOf(sheet))
            }
            lower.endsWith(".json") -> {
                val text = bytes.decodeToString()
                val trimmed = text.trim()
                when {
                    trimmed.startsWith("[") -> XmindCodec.importContentArray(trimmed)
                    else -> decodeFromString(text)
                }
            }
            else -> {
                // try content sniffing
                runCatching {
                    if (isHmm(bytes)) readHmm(bytes) else {
                        val t = bytes.decodeToString()
                        when {
                            t.trimStart().startsWith("{") -> decodeFromString(t)
                            t.trimStart().startsWith("<") -> MindMapDoc(sheets = listOf(TextCodec.importOpmlOrMm(t, name.substringBeforeLast('.'))))
                            else -> null
                        }
                    }
                }.getOrNull()
            }
        }
    }

    fun docTitle(doc: MindMapDoc): String = doc.sheets.firstOrNull()?.title?.ifBlank { "未命名导图" } ?: "未命名导图"

    fun renameSheet(doc: MindMapDoc, index: Int): MindMapDoc = doc

    fun newDoc(sheet: Sheet): MindMapDoc = MindMapDoc(sheets = listOf(sheet))

    fun sanitizeFileName(name: String): String {
        val base = name.trim().ifEmpty { "未命名导图" }
        var out = buildString {
            for (c in base) {
                if (c in "\\/:*?\"<>|\n\r\t" || c.code < 0x20) append('_') else append(c)
            }
        }
        // Windows silently strips trailing dots/spaces; do it ourselves so the dialog name matches.
        out = out.trim(' ', '.', '\u3000')
        if (out.isEmpty()) out = "未命名导图"
        // Reserved DOS device names are not allowed as file names on Windows even with an extension.
        val stem = out.substringBefore('.').trim().uppercase()
        val reserved = stem in DOS_RESERVED || stem.matches(Regex("^(COM|LPT)[1-9]$"))
        if (reserved) out = "_$out"
        // Keep the encoded name under 150 UTF-8 bytes without splitting a surrogate pair.
        val sb = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < out.length) {
            val c = out[i]
            val step = if (c.isHighSurrogate() && i + 1 < out.length && out[i + 1].isLowSurrogate()) 2 else 1
            val chunk = out.substring(i, i + step)
            val n = chunk.encodeToByteArray().size
            if (bytes + n > 150) break
            sb.append(chunk)
            bytes += n
            i += step
        }
        return sb.toString().trim(' ', '.').ifEmpty { "未命名导图" }
    }

    private val DOS_RESERVED = setOf("CON", "PRN", "AUX", "NUL")

    @Suppress("unused")
    private fun emptyJson(): JsonObject = buildJsonObject { }

    @Suppress("unused")
    private fun topicTitle(t: Topic): String = t.title
}
