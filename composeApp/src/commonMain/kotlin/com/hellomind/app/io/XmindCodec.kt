package com.hellomind.app.io

import com.hellomind.app.i18n.L

import com.hellomind.app.model.Ids
import com.hellomind.app.model.MARKER_GLYPHS
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.Relationship
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.pruneDanglingRelations
import com.hellomind.app.platform.ZipCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Best-effort XMind interoperability.
 * Export targets the XMind 2020+ (content.json) container; import reads `content.json` from `.xmind` zips.
 */
object XmindCodec {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ------------------------------------------------------------------ markers

    /**
     * Stable XMind markerId for every glyph in MARKER_GROUPS, in palette order.
     * The first 12 legacy ids keep their historical meaning for older .xmind files;
     * glyphs without a standard XMind id use a private "hm-…" id so export → import is lossless.
     */
    private val xmindMarkerPairs: List<Pair<String, String>> = run {
        val ids = listOf(
            // priority
            "priority-1", "priority-2", "priority-3", "priority-4", "priority-5", "priority-6", "priority-7", "priority-8",
            // progress
            "task-start", "task-quarter", "task-half", "task-done", "task-pause", "task-3quar", "task-5oct", "task-7oct",
            // face
            "hm-face-1", "hm-face-2", "hm-face-3", "hm-face-4", "hm-face-5", "hm-face-6", "hm-face-7", "hm-face-8",
            // arrow
            "arrow-right", "arrow-up", "arrow-down", "arrow-left", "hm-arrow-ne", "hm-arrow-se", "flag-green", "hm-arrow-repeat",
            // flag
            "flag-white", "flag-black", "flag-red-2", "hm-flag-crossed", "hm-flag-blue", "hm-flag-purple", "hm-flag-bookmark", "hm-flag-carp",
            // star
            "star-yellow", "star-orange", "star-green", "star-blue", "flag-red", "flag-orange", "star-purple", "hm-star-crown",
            // symbol
            "symbol-question", "smiley-smile", "heart-red", "pin", "hm-symbol-chat", "hm-symbol-note", "hm-symbol-search", "hm-symbol-attach",
            // resource
            "people-red", "people-blue", "hm-res-calendar", "task-oct", "hm-res-money", "hm-res-folder", "hm-res-link", "hm-res-place"
        )
        val glyphs = MARKER_GLYPHS
        require(glyphs.size == ids.size) { "marker palette and XMind id table diverged" }
        glyphs.zip(ids)
    }

    private val emojiToMarker: Map<String, String> = xmindMarkerPairs.toMap()

    private val markerToEmoji: Map<String, String> = xmindMarkerPairs.associate { (glyph, id) -> id to glyph }

    // ------------------------------------------------------------------ structure

    fun xmindStructureClass(s: StructureType): String = when (s) {
        StructureType.MINDMAP -> "org.xmind.ui.map.unbalanced"
        StructureType.LOGIC_RIGHT -> "org.xmind.ui.logic.right"
        StructureType.LOGIC_LEFT -> "org.xmind.ui.logic.left"
        StructureType.ORG_CHART -> "org.xmind.ui.org-chart.down"
        StructureType.TREE_TABLE -> "org.xmind.ui.tree.right"
        StructureType.TIMELINE -> "org.xmind.ui.timeline.horizontal"
        StructureType.FISHBONE -> "org.xmind.ui.fishbone.leftHeaded"
        StructureType.BRACKET -> "org.xmind.ui.brace.right"
    }

    fun structureFromXmind(classId: String?): StructureType = when {
        classId == null -> StructureType.MINDMAP
        classId.contains("logic.right") -> StructureType.LOGIC_RIGHT
        classId.contains("logic.left") -> StructureType.LOGIC_LEFT
        classId.contains("org-chart") -> StructureType.ORG_CHART
        classId.contains("tree.") || classId.contains("spreadsheet") -> StructureType.TREE_TABLE
        classId.contains("timeline") -> StructureType.TIMELINE
        classId.contains("fishbone") -> StructureType.FISHBONE
        classId.contains("brace") -> StructureType.BRACKET
        else -> StructureType.MINDMAP
    }

    // ------------------------------------------------------------------ export

    fun export(doc: MindMapDoc): ByteArray {
        val sheetsJson = buildJsonArray {
            for (sheet in doc.sheets) {
                addJsonObject {
                    put("id", sheet.id)
                    put("class", "sheet")
                    put("title", sheet.title)
                    put("topicPositioning", "fixed")
                    put("rootTopic", topicToJson(sheet.root, sheet.structure, isRoot = true))
                    if (sheet.relationships.isNotEmpty()) {
                        putJsonArray("relationships") {
                            for (r in sheet.relationships) {
                                addJsonObject {
                                    put("id", r.id)
                                    put("class", "relationship")
                                    put("end1Id", r.from)
                                    put("end2Id", r.to)
                                    if (r.label.isNotBlank()) put("title", r.label)
                                }
                            }
                        }
                    }
                }
            }
        }
        val content = sheetsJson.toString()
        val metadata = buildJsonObject {
            putJsonObject("creator") {
                put("name", "HelloMind")
                put("version", "0.1.5")
            }
            put("activeSheetId", doc.sheets.firstOrNull()?.id ?: "")
        }.toString()
        val manifest = """{"file-entries":{"content.json":{},"metadata.json":{}}}"""
        return ZipCodec.zip(
            linkedMapOf(
                "content.json" to content.encodeToByteArray(),
                "metadata.json" to metadata.encodeToByteArray(),
                "manifest.json" to manifest.encodeToByteArray()
            )
        )
    }

    private fun topicToJson(t: Topic, structure: StructureType, isRoot: Boolean): JsonObject = buildJsonObject {
        put("id", t.id)
        put("class", "topic")
        put("title", t.title)
        if (isRoot) put("structureClass", xmindStructureClass(structure))
        if (t.note.isNotBlank()) {
            putJsonObject("notes") {
                putJsonObject("plain") { put("content", t.note) }
            }
        }
        if (t.labels.isNotEmpty()) {
            putJsonArray("labels") { t.labels.forEach { add(JsonPrimitive(it)) } }
        }
        val markers = t.markers.mapNotNull { emojiToMarker[it] }
        if (markers.isNotEmpty()) {
            putJsonArray("markers") {
                markers.forEach { id -> addJsonObject { put("markerId", id) } }
            }
        }
        if (t.hyperlink.isNotBlank()) put("href", t.hyperlink)
        // Task info is not part of the standard XMind schema; store it in a private field that
        // XMind ignores and HelloMind reads back on import.
        t.task?.let { task ->
            putJsonObject("hm:task") {
                put("progress", task.progress)
                put("priority", task.priority)
            }
        }
        t.style?.let { st ->
            val props = buildJsonObject {
                st.fill?.let { put("svg:fill", it) }
                st.textColor?.let { put("fo:color", it) }
                st.fontSize?.let { put("fo:font-size", "${it}pt") }
                st.bold?.let { put("fo:font-weight", if (it) "bold" else "normal") }
            }
            if (props.isNotEmpty()) {
                putJsonObject("style") {
                    put("id", Ids.next("st"))
                    put("properties", props)
                }
            }
        }
        if (t.children.isNotEmpty()) {
            putJsonObject("children") {
                putJsonArray("attached") {
                    for (c in t.children) add(topicToJson(c, structure, isRoot = false))
                }
            }
        }
    }

    // ------------------------------------------------------------------ import

    fun import(bytes: ByteArray): MindMapDoc? = runCatching { importChecked(bytes) }.getOrNull()

    /** Like [import] but throws [IllegalArgumentException] with a human-readable reason. */
    fun importChecked(bytes: ByteArray): MindMapDoc {
        val isZip = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) throw IllegalArgumentException(L("不是有效的 .xmind 压缩包"))
        val entries = try {
            ZipCodec.unzip(bytes)
        } catch (t: Throwable) {
            throw IllegalArgumentException(L("不是有效的 .xmind 压缩包"), t)
        }
        val content = entries["content.json"]
        if (content == null) {
            if (entries.containsKey("content.xml")) {
                throw IllegalArgumentException(L("该 .xmind 为 XMind 8 旧格式（content.xml），当前版本仅支持 XMind 2020 及以上版本"))
            }
            throw IllegalArgumentException(L("无效的 .xmind 文件：缺少 content.json"))
        }
        return importContentArrayChecked(content.decodeToString())
    }

    fun importContentArray(contentJson: String): MindMapDoc? = runCatching { importContentArrayChecked(contentJson) }.getOrNull()

    fun importContentArrayChecked(contentJson: String): MindMapDoc {
        val root = try {
            json.parseToJsonElement(contentJson)
        } catch (t: Throwable) {
            throw IllegalArgumentException(L("content.json 解析失败：文件内容不是有效的 XMind 数据"), t)
        }
        val arr: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> root["sheets"] as? JsonArray
                ?: throw IllegalArgumentException(L("content.json 解析失败：缺少 sheets 字段"))
            else -> throw IllegalArgumentException(L("content.json 解析失败：数据结构无法识别"))
        }
        val sheets = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val rootTopic = o["rootTopic"] as? JsonObject ?: return@mapNotNull null
            val ids = mutableSetOf<String>()
            val root = parseTopic(rootTopic, ids)
            val structure = structureFromXmind((rootTopic["structureClass"] as? JsonPrimitive)?.contentOrNull)
            val rels = (o["relationships"] as? JsonArray)?.mapNotNull { r ->
                val ro = r as? JsonObject ?: return@mapNotNull null
                val from = ro.str("end1Id"); val to = ro.str("end2Id")
                if (from != null && to != null) Relationship(ro.str("id") ?: Ids.next("r"), from, to, ro.str("title") ?: "") else null
            } ?: emptyList()
            Sheet(
                id = Ids.next("s"),
                title = o.str("title") ?: "Sheet",
                root = root,
                structure = structure,
                relationships = rels
            ).pruneDanglingRelations()
        }
        if (sheets.isEmpty()) throw IllegalArgumentException(L("该 .xmind 文件中没有可导入的画布"))
        return MindMapDoc(sheets = sheets)
    }

    private fun parseTopic(o: JsonObject, seenIds: MutableSet<String>): Topic {
        var id = o.str("id") ?: Ids.next()
        if (!seenIds.add(id)) id = Ids.next()
        val children = ((o["children"] as? JsonObject)?.get("attached") as? JsonArray)?.mapNotNull { c ->
            (c as? JsonObject)?.let { parseTopic(it, seenIds) }
        } ?: emptyList()
        val note = (((o["notes"] as? JsonObject)?.get("plain") as? JsonObject)?.str("content")) ?: ""
        val labels = (o["labels"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        val markers = ((o["markers"] as? JsonArray)?.mapNotNull { m ->
            val mid = (m as? JsonObject)?.str("markerId")
            mid?.let { markerToEmoji[it] ?: markerFallback(it) }
        } ?: emptyList()).distinct()
        val href = o.str("href") ?: ""
        val style = parseStyle(o["style"] as? JsonObject)
        val task = (o["hm:task"] as? JsonObject)?.let { t ->
            TaskInfo(
                progress = (t.str("progress")?.toIntOrNull() ?: 0).coerceIn(0, 100),
                priority = (t.str("priority")?.toIntOrNull() ?: 0).coerceIn(0, 3)
            )
        }
        return Topic(
            id = id, title = o.str("title") ?: "", children = children,
            note = note, labels = labels, markers = markers, hyperlink = href, style = style, task = task
        )
    }

    private fun markerFallback(markerId: String): String? = when {
        markerId.startsWith("priority") -> "❗"
        markerId.startsWith("star") -> "⭐"
        markerId.startsWith("flag") -> "🚀"
        markerId.startsWith("task-done") -> "✅"
        else -> null
    }

    private fun parseStyle(style: JsonObject?): TopicStyle? {
        val props = style?.get("properties") as? JsonObject ?: return null
        val fill = props.str("svg:fill")
        val color = props.str("fo:color")
        val weight = props.str("fo:font-weight")
        val size = props.str("fo:font-size")?.removeSuffix("pt")?.toFloatOrNull()?.toInt()?.coerceIn(8, 200)
        if (fill == null && color == null && weight == null && size == null) return null
        return TopicStyle(fill = fill, textColor = color, fontSize = size, bold = if (weight != null) weight.contains("bold") else null)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}