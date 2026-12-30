package com.hellomind.app.layout

import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.countAll
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Pt(val x: Float, val y: Float)

data class RectF(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    val cx: Float get() = x + w / 2f
    val cy: Float get() = y + h / 2f
    fun contains(px: Float, py: Float): Boolean = px >= x && px <= right && py >= y && py <= bottom
    fun union(o: RectF): RectF {
        val nx = min(x, o.x); val ny = min(y, o.y)
        return RectF(nx, ny, max(right, o.right) - nx, max(bottom, o.bottom) - ny)
    }
    fun inflate(d: Float): RectF = RectF(x - d, y - d, w + d * 2, h + d * 2)
    fun intersects(o: RectF): Boolean = x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

enum class EdgeKind { CURVE, ELBOW, STRAIGHT, BRACKET, FISHBONE, TIMELINE }

data class MapNode(
    val id: String,
    val title: String,
    val lines: List<String>,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val depth: Int,
    val branch: Int,
    val fontSize: Float,
    val bold: Boolean,
    val collapsed: Boolean,
    val hiddenChildren: Int,
    val markers: List<String>,
    val labels: List<String>,
    val hasNote: Boolean,
    val task: TaskInfo?,
    val style: TopicStyle?,
    val hasChildren: Boolean
)

data class MapEdge(
    val from: String,
    val to: String,
    val kind: EdgeKind,
    val branch: Int,
    val depth: Int,
    val start: Pt? = null,
    val end: Pt? = null
)

data class MapFrame(
    val id: String,
    val title: String,
    val summary: Boolean,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
)

data class MapLink(val id: String, val label: String, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val branch: Int)

enum class DecorKind { AXIS, SPINE, TABLE_COL, TABLE_ROW }

data class Decor(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val kind: DecorKind, val branch: Int = -1)

data class MapLayout(
    val nodes: List<MapNode>,
    val edges: List<MapEdge>,
    val frames: List<MapFrame>,
    val links: List<MapLink>,
    val decor: List<Decor>,
    val bounds: RectF,
    val structure: StructureType
) {
    private val nodeMap: Map<String, MapNode> by lazy { nodes.associateBy { it.id } }
    fun node(id: String): MapNode? = nodeMap[id]
    fun hitTest(wx: Float, wy: Float): MapNode? {
        for (i in nodes.indices.reversed()) {
            val n = nodes[i]
            if (wx >= n.x && wx <= n.x + n.w && wy >= n.y && wy <= n.y + n.h) return n
        }
        return null
    }
}

// ---------------------------------------------------------------------------
// Text measurement (approximate, deterministic, works without a font engine)
// ---------------------------------------------------------------------------

data class NodeSize(
    val w: Float,
    val h: Float,
    val lines: List<String>,
    val fs: Float,
    val bold: Boolean,
    val lineH: Float
)

fun lineHeightOf(fs: Float): Float = fs * 1.34f

private fun charWidth(c: Char, fs: Float, bold: Boolean): Float {
    val b = if (bold) 1.045f else 1f
    return when {
        c.code >= 0x2E80 -> fs * 1.0f
        c == ' ' -> fs * 0.32f
        c == '\t' -> fs * 1.2f
        c.isUpperCase() || c.isDigit() -> fs * 0.63f * b
        c in "ilI.,:;'|!()[]" -> fs * 0.34f * b
        c in "mwMW@" -> fs * 0.86f * b
        else -> fs * 0.56f * b
    }
}

/** Code point starting at [i]; surrogate pairs are combined so emoji are measured as one glyph. */
private fun codePointAt(s: String, i: Int): Int {
    val c = s[i]
    if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) {
        return 0x10000 + ((c.code - 0xD800) shl 10) + (s[i + 1].code - 0xDC00)
    }
    return c.code
}

private fun codePointStep(cp: Int): Int = if (cp >= 0x10000) 2 else 1

private fun isWideCodePoint(cp: Int): Boolean =
    cp >= 0x2E80 || cp in 0x2300..0x23FF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp >= 0x1F000

private fun codePointWidth(cp: Int, fs: Float, bold: Boolean): Float {
    // Variation selectors and ZWJ joiners add no width of their own.
    if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D) return 0f
    if (cp >= 0x10000) return fs * 1.02f
    if (cp in 0x2300..0x23FF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF) return fs * 1.02f
    return charWidth(cp.toChar(), fs, bold)
}

fun textWidthOf(text: String, fs: Float, bold: Boolean): Float {
    var w = 0f
    var i = 0
    while (i < text.length) {
        val cp = codePointAt(text, i)
        w += codePointWidth(cp, fs, bold)
        i += codePointStep(cp)
    }
    return w
}

fun wrapText(text: String, fs: Float, bold: Boolean, maxWidth: Float): Pair<Float, List<String>> {
    val raw = text.split('\n')
    val out = mutableListOf<String>()
    var maxLine = 0f
    for (para in raw) {
        if (para.isEmpty()) { out.add(""); continue }
        var start = 0
        var curW = 0f
        var i = 0
        while (i < para.length) {
            val cp = codePointAt(para, i)
            val step = codePointStep(cp)
            val cw = codePointWidth(cp, fs, bold)
            if (curW + cw > maxWidth && i > start) {
                val s = para.substring(start, i)
                // try to break on last space for latin words
                val lastSpace = s.lastIndexOf(' ')
                if (!isWideCodePoint(cp) && lastSpace > 0 && lastSpace >= s.length - 14) {
                    val head = s.substring(0, lastSpace)
                    val tail = s.substring(lastSpace + 1)
                    out.add(head)
                    maxLine = max(maxLine, textWidthOf(head, fs, bold))
                    start = i - tail.length
                    curW = textWidthOf(tail, fs, bold)
                } else {
                    out.add(s)
                    maxLine = max(maxLine, curW)
                    start = i
                    curW = 0f
                }
            }
            curW += cw
            i += step
        }
        if (i > start) {
            val tail = para.substring(start, i)
            out.add(tail)
            maxLine = max(maxLine, textWidthOf(tail, fs, bold))
        }
    }
    return maxLine to out
}

object Metrics {
    const val HGAP = 56f
    const val VGAP = 16f
    const val PAD_X = 64f
    const val FRAME_PAD = 14f

    fun measure(topic: Topic, depth: Int): NodeSize {
        val fs = topic.style?.fontSize?.toFloat() ?: when (depth) {
            0 -> 22f; 1 -> 17f; else -> 15f
        }
        val bold = topic.style?.bold ?: (depth <= 1)
        val padH = when (depth) { 0 -> 26f; 1 -> 18f; else -> 15f }
        val padV = when (depth) { 0 -> 15f; 1 -> 11f; else -> 9f }
        val maxTextW = when (depth) { 0 -> 300f; 1 -> 230f; else -> 220f }
        val prefix = if (topic.markers.isNotEmpty()) topic.markers.joinToString(" ") + " " else ""
        val text = (prefix + topic.title).ifEmpty { " " }
        val (textW, lines) = wrapText(text, fs, bold, maxTextW)
        val lineH = lineHeightOf(fs)
        var w = max(textW + padH * 2f, if (depth == 0) 132f else 56f)
        var h = lines.size * lineH + padV * 2f
        if (topic.labels.isNotEmpty()) {
            val lw = topic.labels.sumOf { (textWidthOf(it, 11f, true) + 20f).toDouble() }.toFloat() + 8f
            w = max(w, lw + padH * 1.4f)
            h += 22f
        }
        if (topic.task != null) h += 14f
        return NodeSize(w, h, lines, fs, bold, lineH)
    }
}

// ---------------------------------------------------------------------------
// Layout tree node
// ---------------------------------------------------------------------------

private class LNode(val topic: Topic, val depth: Int, val branch: Int) {
    val size: NodeSize = Metrics.measure(topic, depth)
    val children = mutableListOf<LNode>()
    var hidden = 0
    var bw: Float = size.w
    var bh: Float = size.h
    var x = 0f
    var y = 0f
    var dw: Float = size.w
    var dh: Float = size.h

    fun box(): MapNode = MapNode(
        id = topic.id, title = topic.title, lines = size.lines,
        x = x, y = y, w = dw, h = dh, depth = depth, branch = branch,
        fontSize = size.fs, bold = size.bold, collapsed = topic.collapsed, hiddenChildren = hidden,
        markers = topic.markers, labels = topic.labels, hasNote = topic.note.isNotBlank(),
        task = topic.task, style = topic.style, hasChildren = topic.children.isNotEmpty()
    )

    fun descendantsFlat(): List<LNode> {
        val out = mutableListOf<LNode>()
        fun walk(n: LNode) { for (c in n.children) { out.add(c); walk(c) } }
        walk(this)
        return out
    }
}

private fun buildTree(t: Topic, depth: Int, branch: Int): LNode {
    val ln = LNode(t, depth, branch)
    if (!t.collapsed) {
        t.children.forEachIndexed { i, c ->
            ln.children += buildTree(c, depth + 1, if (depth == 0) i else branch)
        }
    } else {
        ln.hidden = t.children.sumOf { it.countAll() }
    }
    return ln
}

private class LayoutAcc {
    val nodes = mutableListOf<MapNode>()
    val edges = mutableListOf<MapEdge>()
    val decor = mutableListOf<Decor>()

    fun addTree(root: LNode, edgeKind: EdgeKind) {
        fun walk(n: LNode) {
            nodes += n.box()
            for (c in n.children) {
                edges += MapEdge(from = n.topic.id, to = c.topic.id, kind = edgeKind, branch = c.branch, depth = c.depth)
                walk(c)
            }
        }
        walk(root)
    }
}

object MapLayoutEngine {

    fun layout(sheet: Sheet): MapLayout {
        val root = buildTree(sheet.root, 0, -1)
        val acc = LayoutAcc()
        val s = sheet.structure
        when (s) {
            StructureType.MINDMAP -> layoutMindmap(root, acc)
            StructureType.LOGIC_RIGHT -> layoutHorizontal(root, acc, mirror = false)
            StructureType.LOGIC_LEFT -> layoutHorizontal(root, acc, mirror = true)
            StructureType.ORG_CHART -> layoutOrg(root, acc)
            StructureType.TREE_TABLE -> layoutTreeTable(root, acc)
            StructureType.TIMELINE -> layoutTimeline(root, acc)
            StructureType.FISHBONE -> layoutFishbone(root, acc)
            StructureType.BRACKET -> layoutBracket(root, acc)
        }
        return finish(sheet, acc, s)
    }

    private fun finish(sheet: Sheet, acc: LayoutAcc, structure: StructureType): MapLayout {
        val nodeMap = acc.nodes.associateBy { it.id }
        // frames
        val frames = mutableListOf<MapFrame>()
        for (sm in sheet.summaries) {
            val rects = sm.topics.mapNotNull { nodeMap[it] }.map { RectF(it.x, it.y, it.w, it.h) }
            if (rects.isNotEmpty()) {
                val u = rects.reduce { a, b -> a.union(b) }.inflate(Metrics.FRAME_PAD)
                frames += MapFrame(sm.id, sm.title, true, u.x, u.y, u.w, u.h)
            }
        }
        for (b in sheet.boundaries) {
            val rects = b.topics.mapNotNull { nodeMap[it] }.map { RectF(it.x, it.y, it.w, it.h) }
            if (rects.isNotEmpty()) {
                val u = rects.reduce { a, b2 -> a.union(b2) }.inflate(Metrics.FRAME_PAD + 2f)
                frames += MapFrame(b.id, b.title, false, u.x, u.y, u.w, u.h)
            }
        }
        // links
        val links = sheet.relationships.mapNotNull { r ->
            val a = nodeMap[r.from]; val b = nodeMap[r.to]
            if (a == null || b == null) null else MapLink(r.id, r.label, a.x + a.w / 2, a.y + a.h / 2, b.x + b.w / 2, b.y + b.h / 2, max(a.branch, 0))
        }
        // bounds
        var bounds: RectF? = null
        fun include(r: RectF) { bounds = bounds?.union(r) ?: r }
        acc.nodes.forEach { include(RectF(it.x, it.y, it.w, it.h)) }
        frames.forEach { include(RectF(it.x, it.y, it.w, it.h)) }
        // Decorative spines/axes can extend past the outermost node (e.g. a root-only fishbone
        // or timeline), so include them in the world bounds used by viewport fit and bitmap export.
        acc.decor.forEach {
            include(RectF(min(it.x1, it.x2), min(it.y1, it.y2), abs(it.x2 - it.x1), abs(it.y2 - it.y1)))
        }
        val bnd = (bounds ?: RectF(0f, 0f, 200f, 100f)).inflate(Metrics.PAD_X)
        return MapLayout(acc.nodes, acc.edges, frames, links, acc.decor, bnd, structure)
    }

    // ---------------- horizontal tree (logic / bracket) ----------------

    private fun measureH(n: LNode) {
        n.bh = n.size.h
        n.bw = n.size.w
        if (n.children.isEmpty()) return
        var sum = 0f
        var maxW = 0f
        for (c in n.children) {
            measureH(c)
            sum += c.bh
            maxW = max(maxW, c.bw)
        }
        val total = sum + Metrics.VGAP * (n.children.size - 1)
        n.bh = max(n.size.h, total)
        n.bw = n.size.w + Metrics.HGAP + maxW
    }

    private fun placeH(n: LNode, left: Float, top: Float) {
        n.x = left
        n.y = top + (n.bh - n.size.h) / 2f
        if (n.children.isEmpty()) return
        val total = n.children.sumOf { it.bh.toDouble() }.toFloat() + Metrics.VGAP * (n.children.size - 1)
        var y = top + (n.bh - total) / 2f
        val childLeft = left + n.size.w + Metrics.HGAP
        for (c in n.children) {
            placeH(c, childLeft, y)
            y += c.bh + Metrics.VGAP
        }
    }

    private fun placeLeftH(n: LNode, rightEdge: Float, top: Float) {
        n.x = rightEdge - n.size.w
        n.y = top + (n.bh - n.size.h) / 2f
        if (n.children.isEmpty()) return
        val total = n.children.sumOf { it.bh.toDouble() }.toFloat() + Metrics.VGAP * (n.children.size - 1)
        var y = top + (n.bh - total) / 2f
        val childRight = n.x - Metrics.HGAP
        for (c in n.children) {
            placeLeftH(c, childRight, y)
            y += c.bh + Metrics.VGAP
        }
    }

    private fun mirrorTree(n: LNode) {
        n.x = -(n.x + n.size.w)
        n.children.forEach { mirrorTree(it) }
    }

    private fun layoutHorizontal(root: LNode, acc: LayoutAcc, mirror: Boolean) {
        measureH(root)
        placeH(root, 0f, 0f)
        if (mirror) mirrorTree(root)
        acc.addTree(root, EdgeKind.CURVE)
    }

    private fun layoutBracket(root: LNode, acc: LayoutAcc) {
        measureH(root)
        placeH(root, 0f, 0f)
        acc.addTree(root, EdgeKind.BRACKET)
    }

    // ---------------- mind map (bilateral) ----------------

    private fun layoutMindmap(root: LNode, acc: LayoutAcc) {
        val rights = mutableListOf<LNode>()
        val lefts = mutableListOf<LNode>()
        var rh = 0f
        var lh = 0f
        for (ch in root.children) {
            measureH(ch)
            val h = ch.bh + Metrics.VGAP
            if (rh <= lh) { rights += ch; rh += h } else { lefts += ch; lh += h }
        }
        root.x = 0f
        root.y = 0f
        val rootCx = root.size.w / 2f
        val rootCy = root.size.h / 2f

        val totalR = rights.sumOf { it.bh.toDouble() }.toFloat() + Metrics.VGAP * max(0, rights.size - 1)
        var y = rootCy - totalR / 2f
        val rx = root.size.w + Metrics.HGAP
        for (ch in rights) { placeH(ch, rx, y); y += ch.bh + Metrics.VGAP }

        val totalL = lefts.sumOf { it.bh.toDouble() }.toFloat() + Metrics.VGAP * max(0, lefts.size - 1)
        y = rootCy - totalL / 2f
        for (ch in lefts) { placeLeftH(ch, -Metrics.HGAP, y); y += ch.bh + Metrics.VGAP }

        // keep root at x = 0 (children already positioned relative to it)
        acc.addTree(root, EdgeKind.CURVE)
    }

    // ---------------- org chart (top-down) ----------------

    private fun measureV(n: LNode) {
        n.bw = n.size.w
        n.bh = n.size.h
        if (n.children.isEmpty()) return
        var sumW = 0f
        var maxH = 0f
        for (c in n.children) {
            measureV(c)
            sumW += c.bw
            maxH = max(maxH, c.bh)
        }
        val total = sumW + Metrics.HGAP * (n.children.size - 1)
        n.bw = max(n.size.w, total)
        n.bh = n.size.h + Metrics.VGAP + maxH
    }

    private fun placeV(n: LNode, left: Float, top: Float) {
        n.x = left + (n.bw - n.size.w) / 2f
        n.y = top
        if (n.children.isEmpty()) return
        val total = n.children.sumOf { it.bw.toDouble() }.toFloat() + Metrics.HGAP * (n.children.size - 1)
        var x = left + (n.bw - total) / 2f
        val cy = top + n.size.h + Metrics.VGAP
        for (c in n.children) {
            placeV(c, x, cy)
            x += c.bw + Metrics.HGAP
        }
    }

    private fun layoutOrg(root: LNode, acc: LayoutAcc) {
        measureV(root)
        placeV(root, 0f, 0f)
        acc.addTree(root, EdgeKind.ELBOW)
    }

    // ---------------- tree table ----------------

    private fun layoutTreeTable(root: LNode, acc: LayoutAcc) {
        val all = mutableListOf<LNode>()
        fun walk(n: LNode) { all += n; n.children.forEach(::walk) }
        walk(root)
        val maxDepth = all.maxOf { it.depth }
        val colW = FloatArray(maxDepth + 1) { 128f }
        for (n in all) {
            colW[n.depth] = max(colW[n.depth], n.size.w + 12f)
        }
        for (d in 0..maxDepth) colW[d] = colW[d].coerceIn(132f, 300f)
        val colX = FloatArray(maxDepth + 1)
        var cur = 0f
        for (d in 0..maxDepth) { colX[d] = cur; cur += colW[d] }

        val rowGap = 4f
        var yCursor = 0f
        fun place(n: LNode) {
            val lineH = n.size.lineH
            val rowH = max(40f, n.size.lines.size * lineH + 20f)
            n.x = colX[n.depth] + 4f
            n.y = yCursor
            n.dw = colW[n.depth] - 8f
            n.dh = rowH
            n.bw = n.dw
            n.bh = rowH
            yCursor += rowH + rowGap
            acc.decor += Decor(0f, yCursor - rowGap / 2f, cur, yCursor - rowGap / 2f, DecorKind.TABLE_ROW)
            n.children.forEach { place(it) }
        }
        place(root)
        val totalH = yCursor
        for (d in 0..maxDepth) {
            acc.decor += Decor(colX[d], 0f, colX[d], totalH, DecorKind.TABLE_COL)
        }
        acc.decor += Decor(cur, 0f, cur, totalH, DecorKind.TABLE_COL)
        acc.nodes += all.map { it.box() }
    }

    // ---------------- timeline ----------------

    private fun layoutTimeline(root: LNode, acc: LayoutAcc) {
        val axisY = root.size.h / 2f
        root.x = 0f
        root.y = 0f
        acc.nodes += root.box()
        var cursorX = root.size.w + 104f
        val slotGap = 46f
        var lastCenterX = cursorX
        for ((i, ch) in root.children.withIndex()) {
            val desc = ch.descendantsFlat()
            val descW = desc.maxOfOrNull { it.size.w } ?: 0f
            val slotW = max(max(ch.size.w, descW), 96f)
            val centerX = cursorX + slotW / 2f
            lastCenterX = centerX
            val above = i % 2 == 0
            ch.x = centerX - ch.size.w / 2f
            if (above) {
                ch.y = axisY - 40f - ch.size.h
                var yBottom = ch.y - 12f
                for (d in desc) { d.x = centerX - d.size.w / 2f; d.y = yBottom - d.size.h; yBottom = d.y - 8f }
            } else {
                ch.y = axisY + 40f
                var yTop = ch.y + ch.size.h + 12f
                for (d in desc) { d.x = centerX - d.size.w / 2f; d.y = yTop; yTop = d.y + d.size.h + 8f }
            }
            acc.nodes += ch.box()
            acc.edges += MapEdge(root.topic.id, ch.topic.id, EdgeKind.TIMELINE, ch.branch, ch.depth)
            for (d in desc) {
                acc.nodes += d.box()
                acc.edges += MapEdge(ch.topic.id, d.topic.id, EdgeKind.STRAIGHT, ch.branch, d.depth)
            }
            cursorX += slotW + slotGap
        }
        if (root.children.isNotEmpty()) {
            acc.decor += Decor(root.size.w + 4f, axisY, lastCenterX, axisY, DecorKind.AXIS)
        }
    }

    // ---------------- fishbone ----------------

    private fun layoutFishbone(root: LNode, acc: LayoutAcc) {
        val k = root.children.size
        val slot = 200f
        val spineEnd = max(340f, 120f + k * slot)
        root.x = spineEnd + 56f
        root.y = -root.size.h / 2f
        acc.nodes += root.box()
        acc.decor += Decor(0f, 0f, root.x, 0f, DecorKind.SPINE)
        for ((i, ch) in root.children.withIndex()) {
            val attachX = spineEnd - 70f - i * slot
            val above = i % 2 == 0
            val tipX = attachX - 130f
            val tipY = if (above) -158f else 158f
            ch.x = tipX - ch.size.w / 2f
            ch.y = if (above) tipY - ch.size.h else tipY
            val endAnchor = Pt(tipX, if (above) ch.y + ch.size.h else ch.y)
            acc.nodes += ch.box()
            acc.edges += MapEdge(root.topic.id, ch.topic.id, EdgeKind.FISHBONE, ch.branch, ch.depth, start = Pt(attachX, 0f), end = endAnchor)
            val desc = ch.descendantsFlat()
            var y = if (above) ch.y - 12f else ch.y + ch.size.h + 12f
            for (d in desc) {
                d.x = tipX - d.size.w / 2f
                if (above) { d.y = y - d.size.h; y = d.y - 8f } else { d.y = y; y = d.y + d.size.h + 8f }
                acc.nodes += d.box()
                acc.edges += MapEdge(ch.topic.id, d.topic.id, EdgeKind.STRAIGHT, ch.branch, d.depth)
            }
        }
    }
}
