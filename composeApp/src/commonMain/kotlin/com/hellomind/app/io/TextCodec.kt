package com.hellomind.app.io

import com.hellomind.app.model.Ids
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Topic
import kotlin.math.max

object TextCodec {

    // ------------------------------------------------------------------ Markdown

    fun exportMarkdown(sheet: Sheet): String {
        val sb = StringBuilder()
        fun line(t: Topic, depth: Int) {
            val indent = "  ".repeat(max(0, depth - 3))
            val prefix = when (depth) {
                0 -> "# "
                1 -> "## "
                2 -> "### "
                else -> "$indent- "
            }
            val title = t.title.replace("\n", " ").trim()
            sb.append(prefix).append(title).append('\n')
            if (t.note.isNotBlank()) {
                val np = "  ".repeat(max(0, depth - 2))
                t.note.lines().forEach { l -> sb.append(np).append("> ").append(l).append('\n') }
            }
            t.children.forEach { line(it, depth + 1) }
        }
        line(sheet.root, 0)
        return sb.toString()
    }

    private class MNode(val title: String, val depth: Int) {
        var note: String = ""
        val children = mutableListOf<MNode>()
        fun toTopic(): Topic = Topic(
            id = Ids.next(), title = title, note = note,
            children = children.map { it.toTopic() }
        )
    }

    fun importMarkdown(text: String, fallbackTitle: String = "导入的文档"): Sheet {
        val lines = text.lines()
        var root: MNode? = null
        val stack = mutableListOf<MNode>()
        var lastHeadingDepth = -1
        var lastNode: MNode? = null

        fun attach(node: MNode) {
            val r = root
            if (r == null) {
                root = node
                stack.clear()
                stack.add(node)
                return
            }
            if (node.depth <= 0) {
                r.children.add(node)
                stack.clear()
                stack.add(r)
                stack.add(node)
                return
            }
            while (stack.isNotEmpty() && stack.last().depth >= node.depth) stack.removeAt(stack.size - 1)
            if (stack.isEmpty()) {
                r.children.add(node)
                stack.add(r)
                stack.add(node)
            } else {
                stack.last().children.add(node)
                stack.add(node)
            }
        }

        for (raw in lines) {
            val line = raw.trimEnd()
            if (line.isBlank()) continue
            val trimmed = line.trimStart()
            val lead = line.length - trimmed.length
            when {
                trimmed.startsWith("#") -> {
                    val level = trimmed.takeWhile { it == '#' }.length
                    val title = trimmed.drop(level).trim().ifEmpty { "未命名" }
                    val node = MNode(title, (level - 1).coerceAtLeast(0))
                    attach(node)
                    lastHeadingDepth = node.depth
                    lastNode = node
                }
                trimmed.startsWith("> ") -> {
                    lastNode?.let { it.note = (it.note + trimmed.removePrefix("> ") + "\n") }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                    val indentLevel = lead / 2
                    val depth = max(1, (if (lastHeadingDepth < 0) 0 else lastHeadingDepth + 1) + indentLevel)
                    val title = trimmed.drop(2).trim().ifEmpty { "未命名" }
                    val node = MNode(title, depth)
                    attach(node)
                    lastNode = node
                }
                else -> {
                    lastNode?.let { it.note = (it.note + trimmed + "\n") }
                }
            }
        }
        val r = root ?: MNode(fallbackTitle.ifBlank { "导入的文档" }, 0)
        return Sheet(
            id = Ids.next("s"), title = r.title, root = r.toTopic(),
            structure = StructureType.MINDMAP, themeId = "aurora"
        )
    }

    // ------------------------------------------------------------------ OPML

    fun exportOpml(sheet: Sheet): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<opml version=\"2.0\">\n")
        sb.append("  <head>\n    <title>").append(xmlEscape(sheet.title)).append("</title>\n  </head>\n  <body>\n")
        fun node(t: Topic, indent: String) {
            sb.append(indent).append("<outline text=\"").append(xmlEscape(t.title)).append("\"")
            if (t.note.isNotBlank()) sb.append(" _note=\"").append(xmlEscape(t.note)).append("\"")
            if (t.children.isEmpty()) {
                sb.append("/>\n")
            } else {
                sb.append(">\n")
                t.children.forEach { node(it, "$indent  ") }
                sb.append(indent).append("</outline>\n")
            }
        }
        node(sheet.root, "    ")
        sb.append("  </body>\n</opml>\n")
        return sb.toString()
    }

    fun importOpml(xml: String, fallbackTitle: String = "导入的文档"): Sheet {
        val root = parseOutlineXml(xml, "outline", "text", fallbackTitle)
        return Sheet(id = Ids.next("s"), title = root.title, root = root, structure = StructureType.MINDMAP, themeId = "aurora")
    }

    // ------------------------------------------------------------------ FreeMind

    fun exportFreeMind(sheet: Sheet): String {
        val sb = StringBuilder()
        sb.append("<map version=\"1.0.1\">\n")
        fun node(t: Topic, indent: String, pos: String?) {
            sb.append(indent).append("<node TEXT=\"").append(xmlEscape(t.title)).append("\" ID=\"ID_").append(t.id).append("\"")
            if (pos != null) sb.append(" POSITION=\"").append(pos).append("\"")
            if (t.children.isEmpty()) {
                sb.append("/>\n")
            } else {
                sb.append(">\n")
                t.children.forEachIndexed { i, c -> node(c, "$indent  ", if (i == 0) "right" else null) }
                sb.append(indent).append("</node>\n")
            }
        }
        node(sheet.root, "  ", null)
        sb.append("</map>\n")
        return sb.toString()
    }

    fun importFreeMind(xml: String, fallbackTitle: String = "导入的文档"): Sheet {
        val root = parseOutlineXml(xml, "node", "TEXT", fallbackTitle)
        return Sheet(id = Ids.next("s"), title = root.title, root = root, structure = StructureType.MINDMAP, themeId = "aurora")
    }

    fun importOpmlOrMm(xml: String, fallbackTitle: String): Sheet =
        if (xml.contains("<opml", ignoreCase = true)) importOpml(xml, fallbackTitle)
        else if (xml.contains("<map", ignoreCase = true)) importFreeMind(xml, fallbackTitle)
        else importMarkdown(xml, fallbackTitle)

    // ------------------------------------------------------------------ shared XML outline parser

    private class Raw(val title: String, val note: String) {
        val children = mutableListOf<Raw>()
        fun toTopic(): Topic = Topic(id = Ids.next(), title = title, note = note, children = children.map { it.toTopic() })
    }

    private fun parseOutlineXml(xml: String, tag: String, textAttr: String, fallbackTitle: String): Topic {
        val token = Regex("<$tag\\b([^>]*?)(/?)>|</$tag>")
        val attrRe = Regex("([\\w:.-]+)\\s*=\\s*\"([^\"]*)\"")
        val rootHolder = arrayOfNulls<Raw>(1)
        val stack = ArrayDeque<Raw>()
        for (m in token.findAll(xml)) {
            val full = m.value
            if (full.startsWith("</")) {
                if (stack.isNotEmpty()) stack.removeLast()
                continue
            }
            val attrs = attrRe.findAll(m.groupValues[1]).associate { it.groupValues[1] to xmlUnescape(it.groupValues[2]) }
            val title = (attrs[textAttr] ?: attrs["TEXT"] ?: attrs["text"] ?: attrs["title"] ?: "").ifBlank { "未命名" }
            val note = attrs["_note"] ?: attrs["NOTE"] ?: ""
            val raw = Raw(title, note)
            if (stack.isEmpty()) {
                if (rootHolder[0] == null) rootHolder[0] = raw
            } else {
                stack.last().children.add(raw)
            }
            val selfClosing = m.groupValues[2] == "/" || full.endsWith("/>")
            if (!selfClosing) stack.addLast(raw)
        }
        val rawRoot = rootHolder[0] ?: return Topic(id = Ids.next(), title = fallbackTitle.ifBlank { "导入的文档" })
        return rawRoot.toTopic()
    }

    private fun xmlEscape(s: String): String = buildString {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }

    private fun xmlUnescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val semi = s.indexOf(';', i)
                if (semi > i) {
                    val ent = s.substring(i + 1, semi)
                    val rep = when {
                        ent == "amp" -> "&"
                        ent == "lt" -> "<"
                        ent == "gt" -> ">"
                        ent == "quot" -> "\""
                        ent == "apos" -> "'"
                        ent.startsWith("#x") || ent.startsWith("#X") -> ent.drop(2).toIntOrNull(16)?.let { Char(it) }?.toString()
                        ent.startsWith("#") -> ent.drop(1).toIntOrNull()?.let { Char(it) }?.toString()
                        else -> null
                    }
                    if (rep != null) { sb.append(rep); i = semi + 1; continue }
                }
            }
            sb.append(c); i++
        }
        return sb.toString()
    }
}
