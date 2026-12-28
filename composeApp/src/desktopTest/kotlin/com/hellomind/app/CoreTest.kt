@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.hellomind.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import com.hellomind.app.io.DocCodec
import com.hellomind.app.io.Exporters
import com.hellomind.app.io.TextCodec
import com.hellomind.app.io.XmindCodec
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.Ids
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.Relationship
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Summary
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.blankSheet
import com.hellomind.app.model.countAll
import com.hellomind.app.model.countVisible
import com.hellomind.app.model.findById
import com.hellomind.app.model.flattenVisible
import com.hellomind.app.model.topic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertContentEquals

class CoreTest {

    private fun sampleSheet(structure: StructureType = StructureType.MINDMAP): Sheet {
        val root = topic(
            title = "中心主题",
            children = listOf(
                topic(title = "分支一", children = listOf(topic(title = "子项 A"), topic(title = "子项 B"))),
                topic(title = "分支二", children = listOf(topic(title = "子项 C"))),
                topic(title = "分支三")
            )
        )
        val a = root.children[0]
        val b = root.children[1]
        val styledRoot = root.copy(
            children = listOf(
                a.copy(
                    markers = listOf("⭐", "🔥"),
                    labels = listOf("重点"),
                    note = "这是一段备注",
                    hyperlink = "https://example.com",
                    task = TaskInfo(40, 2),
                    style = TopicStyle(fill = "#FFE4E6", textColor = "#111827", fontSize = 18, bold = true)
                ),
                b.copy(collapsed = false)
            )
        )
        return Sheet(
            id = Ids.next("s"),
            title = "测试导图",
            root = styledRoot,
            structure = structure,
            themeId = "aurora",
            relationships = listOf(Relationship(Ids.next("r"), a.id, b.id, "关联")),
            summaries = listOf(Summary(Ids.next("sm"), listOf(a.id), "概要")),
            boundaries = listOf(Boundary(Ids.next("b"), listOf(b.id), "边界"))
        )
    }

    @Test
    fun modelTreeOperations() {
        val s = sampleSheet()
        assertEquals(6, s.root.countAll())
        assertEquals(6, s.root.flattenVisible().size)
        assertNotNull(s.root.findById(s.root.children[0].children[0].id))
        val collapsed = s.copy(root = s.root.copy(children = s.root.children.mapIndexed { i, c -> if (i == 0) c.copy(collapsed = true) else c }))
        assertEquals(4, collapsed.root.countVisible())
    }

    @Test
    fun templatesAllBuildAndLayout() {
        assertEquals(13, Templates.all.size)
        for (t in Templates.all) {
            val sheet = t.build()
            assertTrue(sheet.root.title.isNotBlank(), "template ${t.id} root title blank")
            assertTrue(sheet.root.children.isNotEmpty(), "template ${t.id} has no children")
            assertTrue(Themes.all.any { it.id == sheet.themeId }, "template ${t.id} theme missing: ${sheet.themeId}")
            val layout = MapLayoutEngine.layout(sheet)
            assertEquals(sheet.root.countVisible(), layout.nodes.size, "template ${t.id} layout node count")
            for (n in layout.nodes) {
                assertTrue(n.w > 0f && n.h > 0f, "template ${t.id} node ${n.id} has empty size")
                assertTrue(n.x.isFinite() && n.y.isFinite(), "template ${t.id} node ${n.id} not finite")
            }
            assertTrue(layout.bounds.w > 0f && layout.bounds.h > 0f)
        }
        assertTrue(MapLayoutEngine.layout(Templates.showcase()).nodes.isNotEmpty())
    }

    @Test
    fun allStructuresLayoutSample() {
        for (st in StructureType.entries) {
            val sheet = sampleSheet(st)
            val layout = MapLayoutEngine.layout(sheet)
            assertEquals(6, layout.nodes.size, "structure $st node count")
            if (st != StructureType.TREE_TABLE) {
                assertTrue(layout.edges.isNotEmpty(), "structure $st has no edges")
            }
            assertTrue(layout.nodes.all { it.x.isFinite() && it.y.isFinite() && it.w > 0 && it.h > 0 }, "structure $st bad geometry")
            val root = layout.nodes.first { it.depth == 0 }
            assertTrue(layout.nodes.all { it.w <= 600f }, "structure $st node too wide")
            assertEquals(1, layout.nodes.count { it.id == root.id })
        }
    }

    @Test
    fun hmmRoundTrip() {
        val doc = MindMapDoc(sheets = listOf(sampleSheet()))
        val bytes = DocCodec.writeHmm(doc)
        assertTrue(DocCodec.isHmm(bytes))
        val back = DocCodec.readHmm(bytes)
        assertEquals(doc, back)
        val parsed = DocCodec.parseAny("x.hmm", bytes)
        assertEquals(doc, parsed)
        val fromJson = DocCodec.decodeFromString(DocCodec.encodeToString(doc))
        assertEquals(doc, fromJson)
    }

    @Test
    fun xmindRoundTrip() {
        val doc = MindMapDoc(sheets = listOf(sampleSheet(StructureType.LOGIC_RIGHT)))
        val bytes = XmindCodec.export(doc)
        assertTrue(bytes.size > 2 && bytes[0] == 'P'.code.toByte())
        val back = XmindCodec.import(bytes)
        assertNotNull(back)
        val s0 = back.sheets.first()
        assertEquals("测试导图", s0.title)
        assertEquals(StructureType.LOGIC_RIGHT, s0.structure)
        assertEquals(6, s0.root.countAll())
        val a = s0.root.children[0]
        assertEquals("分支一", a.title)
        assertEquals(listOf("重点"), a.labels)
        assertTrue(a.markers.isNotEmpty())
        assertEquals("这是一段备注", a.note)
        assertEquals("https://example.com", a.hyperlink)
        assertNotNull(a.task)
        assertEquals(40, a.task!!.progress)
        // tree shape preserved
        assertEquals(listOf("分支一", "分支二"), s0.root.children.map { it.title })
        assertEquals(listOf("子项 A", "子项 B"), a.children.map { it.title })
        // relationships survive
        assertEquals(1, s0.relationships.size)
    }

    @Test
    fun markdownRoundTrip() {
        val sheet = sampleSheet()
        val md = TextCodec.exportMarkdown(sheet)
        assertTrue(md.contains("# 中心主题"), "md: $md")
        assertTrue(md.contains("子项 A"))
        val back = TextCodec.importMarkdown(md)
        assertEquals("中心主题", back.title)
        assertTrue(back.root.countAll() >= 5, "md import lost nodes: ${back.root.countAll()}")
        assertTrue(back.root.flattenVisible().any { it.first.title == "子项 C" })
    }

    @Test
    fun opmlAndFreeMindRoundTrip() {
        val sheet = sampleSheet()
        val opml = TextCodec.exportOpml(sheet)
        assertTrue(opml.contains("<opml"))
        val s1 = TextCodec.importOpml(opml)
        assertEquals(6, s1.root.countAll())
        assertEquals("分支一", s1.root.children[0].title)

        val mm = TextCodec.exportFreeMind(sheet)
        assertTrue(mm.contains("<map"))
        val s2 = TextCodec.importFreeMind(mm)
        assertEquals(6, s2.root.countAll())
        assertTrue(s2.root.flattenVisible().any { it.first.title == "子项 B" })

        val sniffed = DocCodec.parseAny("a.opml", opml.encodeToByteArray())
        assertNotNull(sniffed)
        assertEquals(6, sniffed.sheets.first().root.countAll())

        val sniffed2 = DocCodec.parseAny("a.mm", mm.encodeToByteArray())
        assertNotNull(sniffed2)
        assertEquals(6, sniffed2.sheets.first().root.countAll())

        val sniffed3 = DocCodec.parseAny("a.md", md().encodeToByteArray())
        assertNotNull(sniffed3)
    }

    private fun md(): String = TextCodec.exportMarkdown(sampleSheet())

    @Test
    fun exportersProduceValidFiles() {
        val sheet = sampleSheet(StructureType.MINDMAP)
        val layout = MapLayoutEngine.layout(sheet)
        val theme: MindTheme = Themes.byId(sheet.themeId)

        val png = Exporters.exportPng(layout, theme, sheet.structure, 1f)
        assertTrue(png.size > 1000)
        assertEquals(0x89.toByte(), png[0])
        assertEquals('P'.code.toByte(), png[1])
        val decoded = Image.makeFromEncoded(png).toComposeImageBitmap()
        assertTrue(decoded.width > 10 && decoded.height > 10)

        val jpg = Exporters.exportJpeg(layout, theme, sheet.structure, 1f, 85)
        assertEquals(0xFF.toByte(), jpg[0])
        assertTrue(jpg.size > 500)

        val pdf = Exporters.exportPdf(layout, theme, sheet.structure, 1f)
        assertEquals("%PDF-", pdf.copyOfRange(0, 5).decodeToString(), "pdf header")
        val pdfText = pdf.decodeToString()
        assertTrue(pdfText.contains("%%EOF"))

        val svg = Exporters.exportSvg(layout, theme, sheet.structure)
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("测试导图") || svg.contains("中心主题"))
        assertTrue(svg.contains("子项 A"))
        assertTrue(svg.contains("</svg>"))
    }

    @Test
    fun demoExportFontsRenderable() {
        // exercises every theme end-to-end through the PNG exporter
        val sheet = sampleSheet(StructureType.MINDMAP)
        val layout = MapLayoutEngine.layout(sheet)
        for (t in Themes.all) {
            val png = Exporters.exportPng(layout, t, sheet.structure, 1f)
            assertTrue(png.size > 800, "theme ${t.id} png too small")
        }
    }

    @Test
    fun blankSheetIsValid() {
        val s = blankSheet()
        assertTrue(s.root.title.isNotBlank())
        val layout = MapLayoutEngine.layout(s)
        assertEquals(s.root.countVisible(), layout.nodes.size)
        assertTrue(layout.nodes.size >= 1)
        assertEquals("aurora", s.themeId)
    }
}
