package com.hellomind.app.io

import com.hellomind.app.i18n.L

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
                // Drop trailing blank lines so repeated Markdown export/import cycles stay stable.
                t.note.trimEnd('\n', '\r').lines().forEach { l ->
                    sb.append(np).append("> ").append(l).append('\n')
                }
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

    fun importMarkdown(text: String, fallbackTitle: String = L("导入的文档")): Sheet {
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
            val hashCount = trimmed.takeWhile { it == '#' }.length
            val isHeading = hashCount in 1..6 && (hashCount == trimmed.length || trimmed[hashCount] == ' ' || trimmed[hashCount] == '\t')
            when {
                isHeading -> {
                    val title = trimmed.drop(hashCount).trim().ifEmpty { L("未命名") }
                    val node = MNode(title, (hashCount - 1).coerceAtLeast(0))
                    attach(node)
                    lastHeadingDepth = node.depth
                    lastNode = node
                }
                trimmed.startsWith("> ") -> {
                    lastNode?.let { it.note = (it.note + trimmed.removePrefix("> ") + "\n") }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                    val indentLevel = lead / 2
                    // With a heading above, list items nest under it; in a pure-list document the
                    // indentation alone decides nesting (depth 0 = top-level item).
                    val base = if (lastHeadingDepth < 0) 0 else lastHeadingDepth + 1
                    val depth = (base + indentLevel).coerceAtLeast(0)
                    val title = trimmed.drop(2).trim().ifEmpty { L("未命名") }
                    val node = MNode(title, depth)
                    attach(node)
                    lastNode = node
                }
                else -> {
                    lastNode?.let { it.note = (it.note + trimmed + "\n") }
                }
            }
        }
        val r = root ?: MNode(fallbackTitle.ifBlank { L("导入的文档") }, 0)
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

    fun importOpml(xml: String, fallbackTitle: String = L("导入的文档")): Sheet {
        val root = parseOutlineXml(xml, "outline", "text", fallbackTitle)
        return Sheet(id = Ids.next("s"), title = root.title, root = root, structure = StructureType.MINDMAP, themeId = "aurora")
    }

    // ------------------------------------------------------------------ FreeMind

    fun exportFreeMind(sheet: Sheet): String {
        val sb = StringBuilder()
        sb.append("<map version=\"1.0.1\">\n")
        fun node(t: Topic, indent: String, pos: String?) {
            sb.append(indent).append("<node TEXT=\"").append(xmlEscape(t.title))
                .append("\" ID=\"ID_").append(xmlEscape(t.id)).append("\"")
            if (t.note.isNotBlank()) sb.append(" _note=\"").append(xmlEscape(t.note)).append("\"")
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

    fun importFreeMind(xml: String, fallbackTitle: String = L("导入的文档")): Sheet {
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

    /**
 * Quote-aware scanner for OPML `<outline>` / FreeMind `<node>` trees.
 * Handles single- and double-quoted attribute values, `>` inside attribute values, and
 * skips comments, CDATA sections, processing instructions and DOCTYPE declarations.
 */
private fun parseOutlineXml(xml: String, tag: String, textAttr: String, fallbackTitle: String): Topic {
    val rootHolder = arrayOfNulls<Raw>(1)
    val stack = ArrayDeque<Raw>()
    val n = xml.length
    var i = 0
    while (i < n) {
        val lt = xml.indexOf('<', i)
        if (lt < 0) break
        if (xml.startsWith("<!--", lt)) {
            val end = xml.indexOf("-->", lt + 4)
            i = if (end < 0) n else end + 3
            continue
        }
        if (xml.startsWith("<![CDATA[", lt)) {
            val end = xml.indexOf("]]>", lt + 9)
            i = if (end < 0) n else end + 3
            continue
        }
        if (xml.startsWith("<?", lt)) {
            val end = xml.indexOf("?>", lt + 2)
            i = if (end < 0) n else end + 2
            continue
        }
        if (xml.startsWith("<!", lt)) {
            val end = xml.indexOf('>', lt + 2)
            i = if (end < 0) n else end + 1
            continue
        }
        // Locate the closing '>' of this tag, ignoring any '>' inside quoted attribute values.
        var j = lt + 1
        var quote = '\u0000'
        while (j < n) {
            val c = xml[j]
            if (quote != '\u0000') {
                if (c == quote) quote = '\u0000'
            } else if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '>') {
                break
            }
            j++
        }
        if (j >= n) break
        val inner = xml.substring(lt + 1, j).trim()
        i = j + 1
        if (inner.isEmpty()) continue
        if (inner.startsWith("/")) {
            val closeName = inner.substring(1).trim().substringBefore(' ').substringBefore('\t')
            if (closeName == tag && stack.isNotEmpty()) stack.removeLast()
            continue
        }
        val selfClosing = inner.endsWith("/")
        val body = (if (selfClosing) inner.dropLast(1) else inner).trimEnd()
        val nameEnd = body.indexOfFirst { it.isWhitespace() }.let { if (it < 0) body.length else it }
        val name = body.substring(0, nameEnd)
        if (name != tag) continue
        val attrs = parseAttrs(body.substring(nameEnd))
        val title = (attrs[textAttr] ?: attrs["TEXT"] ?: attrs["text"] ?: attrs["title"] ?: "").ifBlank { L("未命名") }
        val note = attrs["_note"] ?: attrs["NOTE"] ?: ""
        val raw = Raw(title, note)
        if (stack.isEmpty()) {
            if (rootHolder[0] == null) rootHolder[0] = raw
        } else {
            stack.last().children.add(raw)
        }
        if (!selfClosing) stack.addLast(raw)
    }
    val rawRoot = rootHolder[0] ?: return Topic(id = Ids.next(), title = fallbackTitle.ifBlank { L("导入的文档") })
    return rawRoot.toTopic()
}

private fun parseAttrs(s: String): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    val n = s.length
    var i = 0
    while (i < n) {
        while (i < n && s[i].isWhitespace()) i++
        if (i >= n) break
        val nameStart = i
        while (i < n && !s[i].isWhitespace() && s[i] != '=') i++
        val name = s.substring(nameStart, i)
        while (i < n && s[i].isWhitespace()) i++
        if (i < n && s[i] == '=') {
            i++
            while (i < n && s[i].isWhitespace()) i++
            if (i < n && (s[i] == '"' || s[i] == '\'')) {
                val q = s[i]
                i++
                val start = i
                while (i < n && s[i] != q) i++
                out[name] = xmlUnescape(s.substring(start, i))
                if (i < n) i++
            } else {
                val start = i
                while (i < n && !s[i].isWhitespace()) i++
                out[name] = xmlUnescape(s.substring(start, i))
            }
        } else if (name.isNotEmpty()) {
            out[name] = ""
        }
    }
    return out
}

    private fun xmlEscape(s: String): String = buildString {
        for (c in s) {
            when {
                // Characters that are illegal in XML 1.0 (control chars other than tab/newline)
                // would make the exported OPML / FreeMind file unparseable — drop them.
                c.code < 0x20 && c != '\t' && c != '\n' && c != '\r' -> Unit
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c == '\'' -> append("&apos;")
                // Preserve line breaks/tabs inside XML attributes (literal ones are normalized to spaces).
                c == '\n' -> append("&#10;")
                c == '\r' -> append("&#13;")
                c == '\t' -> append("&#9;")
                else -> append(c)
            }
        }
    }

    private fun codePointString(cp: Int): String? {
        if (cp < 0 || cp > 0x10FFFF) return null
        if (cp in 0xD800..0xDFFF) return null
        if (cp < 0x20 && cp != 0x09 && cp != 0x0A && cp != 0x0D) return null
        if (cp <= 0xFFFF) return cp.toChar().toString()
        val v = cp - 0x10000
        return charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }

    private fun xmlUnescape(s: String): String {
        val sb = StringBuilder(s.length)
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
                        ent.startsWith("#x") || ent.startsWith("#X") -> ent.drop(2).toIntOrNull(16)?.let(::codePointString)
                        ent.startsWith("#") -> ent.drop(1).toIntOrNull()?.let(::codePointString)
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