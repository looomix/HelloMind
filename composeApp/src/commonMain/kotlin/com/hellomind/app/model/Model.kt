package com.hellomind.app.model

import com.hellomind.app.i18n.L
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class StructureType(val labelKey: String) {
    MINDMAP("思维导图"),
    LOGIC_RIGHT("逻辑图"),
    LOGIC_LEFT("逻辑图·左"),
    ORG_CHART("组织结构图"),
    TREE_TABLE("树型表格"),
    TIMELINE("时间轴"),
    FISHBONE("鱼骨图"),
    BRACKET("括号图");

    val label: String get() = L(labelKey)
}

@Serializable
data class TaskInfo(
    val progress: Int = 0,
    val priority: Int = 0 // 0 none, 1 low, 2 medium, 3 high
)

@Serializable
data class TopicStyle(
    val fill: String? = null,
    val textColor: String? = null,
    val fontSize: Int? = null,
    val bold: Boolean? = null
)

@Serializable
data class Topic(
    val id: String,
    val title: String = "",
    val children: List<Topic> = emptyList(),
    val note: String = "",
    val labels: List<String> = emptyList(),
    val markers: List<String> = emptyList(),
    val hyperlink: String = "",
    val task: TaskInfo? = null,
    val collapsed: Boolean = false,
    val style: TopicStyle? = null
)

@Serializable
data class Relationship(
    val id: String,
    val from: String,
    val to: String,
    val label: String = ""
)

@Serializable
data class Summary(
    val id: String,
    val topics: List<String>,
    val title: String = ""
)

@Serializable
data class Boundary(
    val id: String,
    val topics: List<String>,
    val title: String = "",
    val color: String? = null
)

@Serializable
data class Sheet(
    val id: String,
    val title: String,
    val root: Topic,
    val structure: StructureType = StructureType.MINDMAP,
    val themeId: String = "aurora",
    val relationships: List<Relationship> = emptyList(),
    val summaries: List<Summary> = emptyList(),
    val boundaries: List<Boundary> = emptyList()
)

@Serializable
data class MindMapDoc(
    val version: Int = FORMAT_VERSION,
    val sheets: List<Sheet>
) {
    companion object {
        const val FORMAT_VERSION = 1
    }
}

object Ids {
    private var counter = 0
    fun next(prefix: String = "t"): String {
        counter += 1
        return prefix + "_" + counter.toString(36) + Random.nextInt(0, 0x10000).toString(36)
    }
}

fun topic(
    id: String = Ids.next(),
    title: String,
    note: String = "",
    labels: List<String> = emptyList(),
    markers: List<String> = emptyList(),
    hyperlink: String = "",
    style: TopicStyle? = null,
    children: List<Topic> = emptyList()
): Topic = Topic(
    id = id, title = title, children = children, note = note, labels = labels,
    markers = markers, hyperlink = hyperlink, style = style
)

// ---------------------------------------------------------------------------
// Tree operations (immutable)
// ---------------------------------------------------------------------------

fun Topic.findById(id: String): Topic? {
    if (this.id == id) return this
    for (c in children) {
        c.findById(id)?.let { return it }
    }
    return null
}

fun Topic.findParentOf(id: String): Topic? {
    if (children.any { it.id == id }) return this
    for (c in children) {
        c.findParentOf(id)?.let { return it }
    }
    return null
}

fun Topic.ancestorsOf(id: String): List<Topic> {
    val path = mutableListOf<Topic>()
    fun walk(node: Topic): Boolean {
        path.add(node)
        if (node.id == id) return true
        for (c in node.children) if (walk(c)) return true
        path.removeAt(path.size - 1)
        return false
    }
    return if (walk(this)) path else emptyList()
}

fun Topic.updateById(id: String, transform: (Topic) -> Topic): Topic {
    if (this.id == id) {
        val next = transform(this)
        return if (next == this) this else next
    }
    var changed = false
    val newChildren = children.map { c ->
        val nc = c.updateById(id, transform)
        if (nc !== c) changed = true
        nc
    }
    return if (changed) copy(children = newChildren) else this
}

/** Update every topic with [transform]; reuses unchanged branches to keep the result stable. */
fun Topic.mapAll(transform: (Topic) -> Topic): Topic {
    val self = transform(this)
    val newChildren = self.children.map { it.mapAll(transform) }
    var childrenChanged = newChildren.size != children.size
    if (!childrenChanged) {
        for (i in children.indices) {
            if (newChildren[i] !== children[i]) { childrenChanged = true; break }
        }
    }
    return if (self === this && !childrenChanged) this
    else self.copy(children = if (childrenChanged) newChildren else self.children)
}

/** Remove topic(s) with [id]; returns pair(newRoot, firstRemoved). Root itself cannot be removed (returns this, null). */
fun Topic.removeById(id: String): Pair<Topic, Topic?> {
    if (this.id == id) return this to null
    var removed: Topic? = null
    fun walk(node: Topic): Topic {
        var rebuilt: MutableList<Topic>? = null
        for ((i, c) in node.children.withIndex()) {
            if (c.id == id) {
                if (removed == null) removed = c
                if (rebuilt == null) rebuilt = node.children.take(i).toMutableList()
            } else {
                val nc = walk(c)
                if (rebuilt != null) {
                    rebuilt.add(nc)
                } else if (nc !== c) {
                    rebuilt = node.children.take(i).toMutableList()
                    rebuilt.add(nc)
                }
            }
        }
        return if (rebuilt == null) node else node.copy(children = rebuilt)
    }
    val newRoot = walk(this)
    return newRoot to removed
}

fun Topic.hasDescendantWith(id: String): Boolean {
    for (c in children) {
        if (c.id == id || c.hasDescendantWith(id)) return true
    }
    return false
}

/** Append child to parent with [parentId]. */
fun Topic.addChild(parentId: String, child: Topic, index: Int = -1): Topic =
    updateById(parentId) { p ->
        val list = p.children.toMutableList()
        if (index < 0 || index > list.size) list.add(child) else list.add(index, child)
        p.copy(children = list, collapsed = false)
    }

/** Insert [newTopic] right after [afterId] among its siblings. Returns root (unchanged if not found). */
fun Topic.insertAfter(afterId: String, newTopic: Topic): Topic {
    val parent = findParentOf(afterId) ?: return this
    val idx = parent.children.indexOfFirst { it.id == afterId }
    if (idx < 0) return this
    return addChild(parent.id, newTopic, idx + 1)
}

/** Move [id] one step up (-1) or down (+1) among siblings. */
fun Topic.moveBy(id: String, delta: Int): Topic {
    val parent = findParentOf(id) ?: return this
    val list = parent.children.toMutableList()
    val idx = list.indexOfFirst { it.id == id }
    val target = idx + delta
    if (idx < 0 || target < 0 || target >= list.size) return this
    val item = list.removeAt(idx)
    list.add(target, item)
    return updateById(parent.id) { it.copy(children = list) }
}

/** Reorder/sibling helpers */
fun Topic.indexOfChild(id: String): Int = children.indexOfFirst { it.id == id }

fun Topic.countAll(): Int = 1 + children.sumOf { it.countAll() }

fun Topic.countVisible(): Int = 1 + if (collapsed) 0 else children.sumOf { it.countVisible() }

fun Topic.flattenVisible(): List<Pair<Topic, Int>> {
    val out = mutableListOf<Pair<Topic, Int>>()
    fun walk(t: Topic, depth: Int) {
        out.add(t to depth)
        if (!t.collapsed) t.children.forEach { walk(it, depth + 1) }
    }
    walk(this, 0)
    return out
}

/** Ids of visible topics matching [predicate], in pre-order — one traversal instead of one per match. */
fun Topic.filterVisible(predicate: (Topic) -> Boolean): List<String> {
    val out = mutableListOf<String>()
    fun walk(t: Topic) {
        if (predicate(t)) out.add(t.id)
        if (!t.collapsed) t.children.forEach(::walk)
    }
    walk(this)
    return out
}

// ---------------------------------------------------------------------------
// Sheet helpers
// ---------------------------------------------------------------------------

fun Sheet.updateRoot(transform: (Topic) -> Topic): Sheet {
    val next = transform(root)
    return if (next == root) this else copy(root = next)
}

fun Sheet.pruneDanglingRelations(): Sheet {
    val valid = mutableSetOf<String>()
    fun collect(t: Topic) {
        valid.add(t.id)
        t.children.forEach(::collect)
    }
    collect(root)
    val nextRelationships = relationships.filter { it.from in valid && it.to in valid }
    val nextSummaries = summaries
        .map { s -> if (s.topics.all { it in valid }) s else s.copy(topics = s.topics.filter { it in valid }) }
        .filter { it.topics.isNotEmpty() }
    val nextBoundaries = boundaries
        .map { b -> if (b.topics.all { it in valid }) b else b.copy(topics = b.topics.filter { it in valid }) }
        .filter { it.topics.isNotEmpty() }
    if (nextRelationships.size == relationships.size &&
        nextSummaries == summaries && nextBoundaries == boundaries) return this
    return copy(
        relationships = nextRelationships,
        summaries = nextSummaries,
        boundaries = nextBoundaries
    )
}

// ---------------------------------------------------------------------------
// Misc
// ---------------------------------------------------------------------------

fun parseHexColor(hex: String): Long? {
    val s = hex.trim().removePrefix("#")
    if (s.length != 6 && s.length != 8) return null
    if (s.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
    val raw = if (s.length == 6) "FF$s" else s
    return raw.toLongOrNull(16)
}

fun Long.toHexColor(): String = "#" + (this and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

/**
 * Semantic marker (emoji glyph rendered by the platform font). Markers stay plain strings in the
 * document model and XMind files, so grouping is a pure UI/interaction layer: an exclusive group
 * behaves like XMind/EdrawMax priority marks (picking one replaces the previous mark in that group).
 */
data class MarkerGroup(
    val id: String,
    val nameKey: String,
    val exclusive: Boolean,
    val markers: List<String>
)

/** Source label keys for the original 12 markers; kept stable for hover tips and localization checks. */
internal val LEGACY_MARKER_LABELS: Map<String, String> = mapOf(
    "⭐" to "星标", "🔥" to "火热", "✅" to "已完成", "❗" to "重要",
    "❓" to "疑问", "💡" to "想法", "🎯" to "目标", "⚠️" to "警示",
    "🚀" to "推进", "❤️" to "喜欢", "📌" to "置顶", "⏰" to "待办"
)

/** Eight semantic marker groups, 64 glyphs in total. */
val MARKER_GROUPS: List<MarkerGroup> = listOf(
    MarkerGroup("priority", "优先级", exclusive = true, markers = listOf("❗", "⚠️", "🔺", "🔝", "1️⃣", "2️⃣", "3️⃣", "4️⃣")),
    MarkerGroup("progress", "进度", exclusive = true, markers = listOf("⬜", "🟨", "🟩", "✅", "🔄", "⏳", "🕒", "🏁")),
    MarkerGroup("face", "表情", exclusive = true, markers = listOf("😀", "🙂", "😐", "😕", "😟", "😡", "😍", "🤔")),
    MarkerGroup("arrow", "箭头", exclusive = false, markers = listOf("➡️", "⬆️", "⬇️", "⬅️", "↗️", "↘️", "🚀", "🔁")),
    MarkerGroup("flag", "旗帜", exclusive = true, markers = listOf("🏳️", "🏴", "🚩", "🎌", "⚑", "⚐", "🔖", "🎏")),
    MarkerGroup("star", "星标", exclusive = true, markers = listOf("⭐", "🌟", "✨", "💫", "🎯", "🔥", "🏆", "👑")),
    MarkerGroup("symbol", "符号", exclusive = false, markers = listOf("❓", "💡", "❤️", "📌", "💬", "📝", "🔍", "📎")),
    MarkerGroup("resource", "资源", exclusive = false, markers = listOf("👤", "👥", "📅", "⏰", "💰", "📁", "🔗", "📍"))
)

/** Flat list of all 64 marker glyphs in palette order. */
val MARKER_GLYPHS: List<String> = MARKER_GROUPS.flatMap { it.markers }

fun markerGroupOf(marker: String): MarkerGroup? = MARKER_GROUPS.firstOrNull { marker in it.markers }

/** Localized name for a single marker (used by hover tips and accessibility labels). */
fun markerDisplayName(marker: String): String {
    val legacy = LEGACY_MARKER_LABELS[marker]
    if (legacy != null) return com.hellomind.app.i18n.L(legacy)
    val group = markerGroupOf(marker) ?: return marker
    val index = group.markers.indexOf(marker)
    return "${com.hellomind.app.i18n.L(group.nameKey)} ${index + 1}"
}