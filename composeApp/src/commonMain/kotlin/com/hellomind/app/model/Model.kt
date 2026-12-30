package com.hellomind.app.model

import com.hellomind.app.i18n.L
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class StructureType(val labelKey: String, val descKey: String) {
    MINDMAP("思维导图", "向右左均衡发散"),
    LOGIC_RIGHT("逻辑图", "自左向右单向展开"),
    LOGIC_LEFT("逻辑图·左", "自右向左单向展开"),
    ORG_CHART("组织结构图", "自顶向下分层"),
    TREE_TABLE("树型表格", "按层级分列的表格"),
    TIMELINE("时间轴", "沿横轴交替排布"),
    FISHBONE("鱼骨图", "因果分析骨架"),
    BRACKET("括号图", "整体与局部的包含关系");

    val label: String get() = L(labelKey)
    val desc: String get() = L(descKey)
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

/** Update every topic with [transform]; returns new root. */
fun Topic.mapAll(transform: (Topic) -> Topic): Topic {
    val self = transform(this)
    return self.copy(children = self.children.map { it.mapAll(transform) })
}

/** Remove topic by id; returns pair(newRoot, removed). Root itself cannot be removed (returns this, null). */
fun Topic.removeById(id: String): Pair<Topic, Topic?> {
    if (this.id == id) return this to null
    var removed: Topic? = null
    fun walk(node: Topic): Topic {
        if (node.children.none { it.id == id || it.hasDescendantWith(id) }) return node
        val newChildren = mutableListOf<Topic>()
        for (c in node.children) {
            if (c.id == id) {
                removed = c
            } else {
                newChildren.add(walk(c))
            }
        }
        return node.copy(children = newChildren)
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

/** Detach topic [id] and append it as the last child of [newParentId]. No-op if target is a descendant of topic. */
fun Topic.moveInto(id: String, newParentId: String): Topic {
    if (id == newParentId) return this
    val node = findById(id) ?: return this
    if (node.hasDescendantWith(newParentId)) return this
    if (findParentOf(id)?.id == newParentId) return this
    val (without, removed) = removeById(id)
    if (removed == null) return this
    return without.addChild(newParentId, removed)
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

/** Find the nearest sibling of [id] in the given direction among visible nodes (pre-order). */
fun Topic.nextVisible(id: String, step: Int): Topic? {
    val flat = flattenVisible()
    val idx = flat.indexOfFirst { it.first.id == id }
    if (idx < 0) return null
    val n = idx + step
    return if (n in flat.indices) flat[n].first else null
}

// ---------------------------------------------------------------------------
// Sheet helpers
// ---------------------------------------------------------------------------

fun Sheet.updateRoot(transform: (Topic) -> Topic): Sheet {
    val next = transform(root)
    return if (next == root) this else copy(root = next)
}

fun Sheet.pruneDanglingRelations() : Sheet {
    val valid = root.mapAll { it }.let { r -> mutableSetOf<String>().also { set -> fun walk(t: Topic) { set.add(t.id); t.children.forEach(::walk) }; walk(r) } }
    return copy(
        relationships = relationships.filter { it.from in valid && it.to in valid },
        summaries = summaries.map { s -> s.copy(topics = s.topics.filter { it in valid }) }.filter { it.topics.isNotEmpty() },
        boundaries = boundaries.map { b -> b.copy(topics = b.topics.filter { it in valid }) }.filter { it.topics.isNotEmpty() }
    )
}

// ---------------------------------------------------------------------------
// Misc
// ---------------------------------------------------------------------------

fun parseHexColor(hex: String): Long? {
    val s = hex.trim().removePrefix("#")
    return when (s.length) {
        6 -> ("FF$s").toLong(16)
        8 -> s.toLong(16)
        else -> null
    }
}

fun Long.toHexColor(): String = "#" + (this and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()

/** Marker palette (emoji based, rendered by the platform font). */
val MARKER_PALETTE: List<Pair<String, String>> = listOf(
    "⭐" to "星标",
    "🔥" to "火热",
    "✅" to "已完成",
    "❗" to "重要",
    "❓" to "疑问",
    "💡" to "想法",
    "🎯" to "目标",
    "⚠️" to "警示",
    "🚀" to "推进",
    "❤️" to "喜欢",
    "📌" to "置顶",
    "⏰" to "待办"
)