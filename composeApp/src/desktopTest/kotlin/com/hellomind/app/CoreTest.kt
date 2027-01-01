@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.hellomind.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import com.hellomind.app.io.DocCodec
import com.hellomind.app.i18n.AppLanguage
import com.hellomind.app.i18n.ArStrings
import com.hellomind.app.i18n.DeStrings
import com.hellomind.app.i18n.EnStrings
import com.hellomind.app.i18n.EsStrings
import com.hellomind.app.i18n.FrStrings
import com.hellomind.app.i18n.I18n
import com.hellomind.app.i18n.JaStrings
import com.hellomind.app.i18n.KoStrings
import com.hellomind.app.i18n.L
import com.hellomind.app.i18n.RuStrings
import com.hellomind.app.i18n.ZhTwStrings
import com.hellomind.app.io.Exporters
import com.hellomind.app.io.TextCodec
import com.hellomind.app.io.XmindCodec
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.layout.textWidthOf
import com.hellomind.app.layout.wrapText
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.UiPrefs
import com.hellomind.app.state.UiPrefsCodec
import com.hellomind.app.model.Boundary
import com.hellomind.app.model.Ids
import com.hellomind.app.model.LEGACY_MARKER_LABELS
import com.hellomind.app.model.MARKER_GLYPHS
import com.hellomind.app.model.MARKER_GROUPS
import com.hellomind.app.model.MindMapDoc
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.QuickStyles
import com.hellomind.app.model.Relationship
import com.hellomind.app.model.Sheet
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.Summary
import com.hellomind.app.model.TEMPLATE_CATEGORIES
import com.hellomind.app.model.TaskInfo
import com.hellomind.app.model.TemplateVariant
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.model.Topic
import com.hellomind.app.model.TopicStyle
import com.hellomind.app.model.blankSheet
import com.hellomind.app.model.countAll
import com.hellomind.app.model.countVisible
import com.hellomind.app.model.findById
import com.hellomind.app.model.flattenVisible
import com.hellomind.app.model.parseHexColor
import com.hellomind.app.model.pruneDanglingRelations
import com.hellomind.app.model.topic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
        // 47 example/guide templates + 8 blank structure starters.
        assertEquals(55, Templates.all.size)
        assertEquals(47, Templates.all.count { it.variant == TemplateVariant.EXAMPLE })
        assertEquals(8, Templates.all.count { it.categoryKey == "结构" && it.variant == TemplateVariant.BLANK })
        assertEquals(55, Templates.all.map { it.id }.toSet().size, "duplicate template id")
        assertEquals(6, Templates.featured.size)
        assertEquals(24, Themes.all.size)
        assertEquals(24, Themes.all.map { it.id }.toSet().size, "duplicate theme id")
        fun blankTitles(t: Topic): Int =
            (if (t.title.isBlank()) 1 else 0) + t.children.sumOf { blankTitles(it) }
        for (t in Templates.all) {
            assertTrue(t.id.isNotBlank(), "template id blank")
            assertTrue(t.name.isNotBlank(), "template ${t.id} name blank")
            assertTrue(t.desc.isNotBlank(), "template ${t.id} desc blank")
            assertTrue(t.categoryKey in TEMPLATE_CATEGORIES, "template ${t.id} category missing: ${t.categoryKey}")
            assertTrue(t.category.isNotBlank(), "template ${t.id} localized category blank")
            val sheet = assertNotNull(runCatching { t.build() }.getOrNull(), "template ${t.id} build failed")
            assertTrue(sheet.root.title.isNotBlank(), "template ${t.id} root title blank")
            assertTrue(sheet.root.children.size >= 3, "template ${t.id} too few branches")
            assertEquals(0, blankTitles(sheet.root), "template ${t.id} blank topic titles")
            assertTrue(Themes.all.any { it.id == sheet.themeId }, "template ${t.id} theme missing: ${sheet.themeId}")
            assertEquals(t.structure, sheet.structure, "template ${t.id} structure mismatch")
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
    fun everyDynamicLocalizedKeyHasTranslations() {
        val keys = buildSet {
            addAll(TEMPLATE_CATEGORIES)
            Templates.all.forEach { add(it.nameKey); add(it.descKey); add(it.categoryKey) }
            TemplateVariant.entries.forEach { add(it.labelKey) }
            MARKER_GROUPS.forEach { add(it.nameKey) }
            addAll(LEGACY_MARKER_LABELS.values)
            QuickStyles.all.forEach { add(it.nameKey) }
            Themes.all.forEach { add(it.name) }
        }
        val maps = mapOf(
            AppLanguage.ZH_TW to ZhTwStrings.map,
            AppLanguage.EN to EnStrings.map,
            AppLanguage.KO to KoStrings.map,
            AppLanguage.JA to JaStrings.map,
            AppLanguage.RU to RuStrings.map,
            AppLanguage.DE to DeStrings.map,
            AppLanguage.FR to FrStrings.map,
            AppLanguage.ES to EsStrings.map,
            AppLanguage.AR to ArStrings.map
        )
        for ((lang, map) in maps) {
            val missing = keys.filter { it !in map }
            assertTrue(missing.isEmpty(), "${lang.id} missing translations: ${missing.joinToString()}")
        }
    }

    @Test
    fun templateFavoritesAndRecentsStayBoundedAndOrdered() {
        val st = EditorState(persistEnabled = false)
        st.noteTemplateUsed("meeting")
        st.noteTemplateUsed("swot")
        st.noteTemplateUsed("meeting")
        assertEquals(listOf("meeting", "swot"), st.recentTemplates)
        for (i in 0 until 12) st.noteTemplateUsed("tpl$i")
        assertEquals(8, st.recentTemplates.size)
        assertEquals("tpl11", st.recentTemplates.first())

        st.toggleTemplateFavorite("reading")
        st.toggleTemplateFavorite("reading")
        assertTrue(st.favoriteTemplates.isEmpty())
        st.toggleTemplateFavorite("reading")
        st.toggleTemplateFavorite("swot")
        assertEquals(listOf("reading", "swot"), st.favoriteTemplates)

        val prefs = UiPrefsCodec.sanitize(
            UiPrefs(
                recentTemplates = listOf(" ", "a", "a", "x".repeat(90)),
                favoriteTemplates = List(210) { "t$it" }
            )
        )
        assertEquals(listOf("a"), prefs.recentTemplates)
        assertEquals(200, prefs.favoriteTemplates?.size)
    }

    @Test
    fun markerGroupsAreCompleteAndExclusiveGroupsReplace() {
        assertEquals(8, MARKER_GROUPS.size)
        assertEquals(64, MARKER_GROUPS.sumOf { it.markers.size })
        assertEquals(64, MARKER_GROUPS.flatMap { it.markers }.toSet().size, "marker glyphs must be unique")
        assertEquals(64, MARKER_GLYPHS.size)
        assertEquals(8, MARKER_GROUPS.map { it.id }.toSet().size)

        val st = EditorState(persistEnabled = false)
        val s = sampleSheet()
        st.openDoc("markers.hmm", MindMapDoc(sheets = listOf(s)))
        st.selectedId = s.root.children.first().id
        val target = s.root.children.first().id
        st.toggleMarker("❗")
        st.toggleMarker("🔺")
        val afterPriority = st.sheet.root.findById(target)!!.markers
        assertTrue("🔺" in afterPriority)
        assertFalse("❗" in afterPriority, "exclusive priority group must replace previous mark")
        st.toggleMarker("💡")
        st.toggleMarker("❓")
        val afterSymbols = st.sheet.root.findById(target)!!.markers
        assertTrue("💡" in afterSymbols && "❓" in afterSymbols, "non-exclusive group keeps multiple marks")
        st.toggleMarker("🔺")
        assertFalse("🔺" in st.sheet.root.findById(target)!!.markers)
    }

    @Test
    fun quickStylesApplyAndUndoAsOneStep() {
        val st = EditorState(persistEnabled = false)
        val s = sampleSheet()
        st.openDoc("styles.hmm", MindMapDoc(sheets = listOf(s)))
        val target = s.root.children.first()
        st.selectedId = target.id
        st.applyQuickStyle("warm")
        val styled = st.sheet.root.findById(target.id)!!
        assertEquals("#FFE8D6", styled.style?.fill)
        assertEquals("#8A3B12", styled.style?.textColor)
        assertEquals(false, styled.style?.bold)
        assertTrue(st.canUndo)
        st.undo()
        // sampleSheet 的分支一本就带样式，撤销应恢复原始样式而不是清空。
        val restored = st.sheet.root.findById(target.id)!!
        assertEquals("#FFE4E6", restored.style?.fill)
        assertEquals("#111827", restored.style?.textColor)
        assertEquals(true, restored.style?.bold)
        assertFalse(st.canUndo)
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
        assertEquals(40, a.task.progress)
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

    // ------------------------------------------------------------------ hardening tests

    @Test
    fun sanitizeFileNameHandlesWindowsRules() {
        assertEquals("报告", DocCodec.sanitizeFileName("报告..."))
        assertEquals("_CON", DocCodec.sanitizeFileName("CON"))
        assertEquals("_CON.txt", DocCodec.sanitizeFileName("CON.txt"))
        assertEquals("_nul", DocCodec.sanitizeFileName("nul"))
        assertEquals("_COM1", DocCodec.sanitizeFileName("COM1"))
        assertEquals("_lpt9", DocCodec.sanitizeFileName("lpt9"))
        assertEquals("a_b_c", DocCodec.sanitizeFileName("a/b:c"))
        assertEquals(L("未命名导图"), DocCodec.sanitizeFileName("   ...  "))
        assertEquals("COM10", DocCodec.sanitizeFileName("COM10"))
        val long = "很长的标题".repeat(40)
        val safe = DocCodec.sanitizeFileName(long)
        assertTrue(safe.isNotEmpty())
        assertTrue(safe.encodeToByteArray().size <= 150, "utf8 bytes: ${safe.encodeToByteArray().size}")
        // an emoji that straddles the byte budget must not be split in half
        val emojiName = "a".repeat(145) + "🚀🚀🚀"
        val safeEmoji = DocCodec.sanitizeFileName(emojiName)
        assertTrue(safeEmoji.encodeToByteArray().size <= 150)
        for (i in safeEmoji.indices) {
            val c = safeEmoji[i]
            if (c.isHighSurrogate()) assertTrue(i + 1 < safeEmoji.length && safeEmoji[i + 1].isLowSurrogate())
        }
    }

    @Test
    fun markdownListNesting() {
        val md = "- 一\n- 二\n  - 二点一\n- 三\n"
        val sheet = TextCodec.importMarkdown(md)
        assertEquals("一", sheet.root.title)
        assertEquals(listOf("二", "三"), sheet.root.children.map { it.title })
        assertEquals(listOf("二点一"), sheet.root.children[0].children.map { it.title })

        // heading + list
        val md2 = "# 提纲\n- 甲\n  - 甲一\n- 乙\n"
        val s2 = TextCodec.importMarkdown(md2)
        assertEquals("提纲", s2.root.title)
        assertEquals(listOf("甲", "乙"), s2.root.children.map { it.title })
        assertEquals(listOf("甲一"), s2.root.children[0].children.map { it.title })
    }

    @Test
    fun opmlAttributeWithAngleBracketAndComments() {
        val xml = """
            <?xml version="1.0"?>
            <opml version="2.0"><body>
              <!-- <outline text="ghost"/> -->
              <outline text="A &gt; B" _note='x > y'>
                <outline text="a>b"/>
                <outline text='single "quoted"'/>
              </outline>
            </body></opml>
        """.trimIndent()
        val s = TextCodec.importOpml(xml)
        assertEquals("A > B", s.root.title)
        assertEquals("x > y", s.root.note)
        assertEquals(listOf("a>b", "single \"quoted\""), s.root.children.map { it.title })
    }

    @Test
    fun xmindFiltersUnknownMarkersAndExplainsErrors() {
        val content = """[{"id":"s","title":"T","rootTopic":{"id":"r","title":"R","children":{"attached":[{"id":"a","title":"A","markers":[{"markerId":"star-yellow"},{"markerId":"star-yellow"},{"markerId":"unknown-weird"},{"markerId":"task-start"}]}]}}}]"""
        val doc = XmindCodec.importContentArrayChecked(content)
        val a = doc.sheets[0].root.children[0]
        // star-yellow 去重，unknown-weird 丢弃，task-start 对应进度组的未开始标记
        assertEquals(listOf("⭐", "⬜"), a.markers)

        val notZip = assertFailsWith<IllegalArgumentException> { XmindCodec.importChecked("hello".encodeToByteArray()) }
        assertTrue(notZip.message!!.contains(".xmind"))
        val old = assertFailsWith<IllegalArgumentException> {
            XmindCodec.importChecked(com.hellomind.app.platform.ZipCodec.zip(mapOf("content.xml" to "<xmind/>".encodeToByteArray())))
        }
        assertTrue(old.message!!.contains("XMind 8"))
        val missing = assertFailsWith<IllegalArgumentException> {
            XmindCodec.importChecked(com.hellomind.app.platform.ZipCodec.zip(mapOf("metadata.json" to "{}".encodeToByteArray())))
        }
        assertTrue(missing.message!!.contains("content.json"))
        assertTrue(XmindCodec.import("hello".encodeToByteArray()) == null)
    }

    @Test
    fun emojiWrapKeepsSurrogatePairs() {
        val emoji = "🚀"
        val (_, lines) = wrapText(emoji.repeat(6), 16f, false, 60f)
        assertTrue(lines.size >= 2, "expected wrapping, got $lines")
        for (l in lines) {
            assertTrue(l.isNotEmpty())
            assertTrue(l.length % 2 == 0, "split surrogate pair in: $l")
            for (i in l.indices) {
                val c = l[i]
                if (c.isHighSurrogate()) assertTrue(i + 1 < l.length && l[i + 1].isLowSurrogate())
            }
            assertTrue(l.codePointsCompat().all { cp -> cp >= 0x10000 })
        }
        assertEquals(2 * 16f * 1.02f, textWidthOf(emoji + emoji, 16f, false), 0.001f)
        // vs16 (U+FE0F) adds no width of its own
        assertEquals(textWidthOf("⚠", 16f, false), textWidthOf("⚠\uFE0F", 16f, false), 0.001f)
    }

    private fun String.codePointsCompat(): List<Int> {
        val out = mutableListOf<Int>()
        var i = 0
        while (i < length) {
            val c = this[i]
            if (c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) {
                out.add(0x10000 + ((c.code - 0xD800) shl 10) + (this[i + 1].code - 0xDC00))
                i += 2
            } else {
                out.add(c.code)
                i++
            }
        }
        return out
    }

    @Test
    fun exportSizeStaysUniformAndBounded() {
        val (w, h) = Exporters.renderPixelSize(20000f, 10000f, 2f)
        assertTrue(w <= Exporters.MAX_DIM && h <= Exporters.MAX_DIM)
        assertEquals(2.0, w.toDouble() / h.toDouble(), 0.02)
        assertTrue(w.toDouble() * h.toDouble() <= Exporters.MAX_PIXELS * 1.01)
        val (w2, h2) = Exporters.renderPixelSize(10000f, 10000f, 2f)
        assertTrue(w2.toDouble() * h2.toDouble() <= Exporters.MAX_PIXELS * 1.01)
        assertEquals(1.0, w2.toDouble() / h2.toDouble(), 0.02)
        val (w3, h3) = Exporters.renderPixelSize(400f, 300f, 2f)
        assertEquals(800, w3)
        assertEquals(600, h3)
    }

    @Test
    fun editorUndoDirtyTracking() {
        val st = EditorState()
        assertFalse(st.dirty)
        assertFalse(st.canUndo)
        // no-op edits do not create an undo entry
        st.edit { it }
        st.setStructure(StructureType.MINDMAP)
        assertFalse(st.canUndo)
        assertFalse(st.dirty)

        val rootId = st.sheet.root.id
        st.select(rootId)
        st.toggleBold() // root is bold by default → real change
        assertTrue(st.canUndo)
        assertTrue(st.dirty)
        val edited = st.doc

        st.undo()
        assertFalse(st.dirty, "undo back to the saved document must clear dirty")
        st.redo()
        assertTrue(st.dirty)
        assertEquals(edited, st.doc)

        // deleting reports how many topics went away and undo restores them
        val child = st.sheet.root.children.first()
        st.select(child.id)
        val before = st.sheet.root.countAll()
        st.deleteSelected()
        assertEquals(before - child.countAll(), st.sheet.root.countAll())
        st.undo()
        assertEquals(before, st.sheet.root.countAll())

        // adding a duplicate label is a no-op
        st.select(child.id)
        st.addLabel("标签A")
        val afterFirst = st.doc
        st.addLabel("标签A")
        assertEquals(afterFirst, st.doc)
        assertEquals(L("标签已存在"), st.toast)
    }

    // ------------------------------------------------------------------ review-round tests

    @Test
    fun saveTargetNeverOverwritesForeignFormats() {
        val st = EditorState()
        st.openDoc("plan.xmind", MindMapDoc(sheets = listOf(sampleSheet())))
        // Saving a document opened from .xmind / .md must produce a .hmm file, not overwrite the source.
        val target = st.saveTargetName()
        assertTrue(target.endsWith(".hmm"), "target: $target")
        assertFalse(target.endsWith(".xmind"), "target: $target")
        assertEquals("测试导图.hmm", target)

        st.openDoc("notes.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        assertEquals("notes.hmm", st.saveTargetName())
        st.markSaved("notes.hmm")
        assertEquals("notes.hmm", st.saveTargetName())
    }

    @Test
    fun discardToHomeDropsAbandonedDocument() {
        val st = EditorState()
        val root = st.sheet.root
        st.toggleBold() // root bold by default → dirty
        assertTrue(st.dirty)
        st.discardToHome()
        assertFalse(st.dirty)
        assertEquals(com.hellomind.app.state.Screen.HOME, st.screen)
        assertFalse(st.canUndo)
        assertTrue(st.toast == null)
        // The fresh blank document must not carry the discarded one's edits.
        assertTrue(st.sheet.root.id != root.id)
        assertEquals(false, st.selectedId == null)
    }

    @Test
    fun inlineCanvasEditIsCommittedOnSavePath() {
        val st = EditorState()
        val child = st.sheet.root.children.first()
        st.select(child.id)
        st.startEdit(child.id)
        st.editingDraft = "直接输入的新标题"
        assertNotNull(st.editingId)
        st.commitEdit()
        assertEquals(null, st.editingId)
        assertEquals("直接输入的新标题", st.sheet.root.findById(child.id)!!.title)
        assertTrue(st.dirty)
        st.undo()
        assertEquals(child.title, st.sheet.root.findById(child.id)!!.title)
    }

    @Test
    fun markdownHashWithoutSpaceIsNotAHeading() {
        val s = TextCodec.importMarkdown("# 主题\n#标签不是标题\n- 子项\n")
        assertEquals("主题", s.root.title)
        assertEquals(listOf("子项"), s.root.children.map { it.title })
        assertTrue(s.root.note.contains("#标签不是标题"))

        val s2 = TextCodec.importMarkdown("### 三级标题\n正文\n")
        assertEquals("三级标题", s2.root.title)
        assertEquals(0, s2.root.children.size)
    }

    @Test
    fun xmlAndSvgStripIllegalControlCharacters() {
        val sheet = sampleSheet().let { s ->
            s.copy(title = "标题\u0001带控制符", root = s.root.copy(title = "A\u0002B"))
        }
        val opml = TextCodec.exportOpml(sheet)
        assertFalse(opml.contains('\u0001'))
        assertFalse(opml.contains('\u0002'))
        val mm = TextCodec.exportFreeMind(sheet)
        assertFalse(mm.contains('\u0001'))
        val svg = Exporters.exportSvg(MapLayoutEngine.layout(sheet), Themes.byId(sheet.themeId), sheet.structure)
        assertFalse(svg.contains('\u0001'))
        assertFalse(svg.contains('\u0002'))
    }

    @Test
    fun xmindKeepsEveryPaletteMarker() {
        val palette = MARKER_GLYPHS
        val root = topic(title = "根", children = listOf(topic(title = "全标记", markers = palette)))
        val doc = MindMapDoc(sheets = listOf(Sheet(id = "s1", title = "标记", root = root)))
        val back = XmindCodec.importChecked(XmindCodec.export(doc))
        assertEquals(palette, back.sheets.first().root.children.first().markers)
    }

    @Test
    fun exportMenuCoversAllAdvertisedFormats() {
        val exts = ExportKind.entries.map { it.ext }.toSet()
        assertEquals(setOf("png", "jpg", "svg", "pdf", "md", "opml", "mm", "xmind"), exts)
        val jpg = Exporters.exportJpeg(
            MapLayoutEngine.layout(sampleSheet()), Themes.byId("aurora"), StructureType.MINDMAP, 1f
        )
        assertEquals(0xFF.toByte(), jpg[0])
        assertEquals(0xD8.toByte(), jpg[1])
        assertEquals(ExportKind.XMIND, ExportKind.byExt("xmind"))
        assertEquals(ExportKind.PNG, ExportKind.byExt("PNG"))
        assertEquals(null, ExportKind.byExt("unknown"))
        assertTrue(ExportKind.entries.all { it.group.isNotBlank() })
    }

    @Test
    fun setAllCollapsedIsOneUndoableStepAndKeepsRootOpen() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        assertEquals(6, st.sheet.root.flattenVisible().size)

        st.setAllCollapsed(true)
        // root stays expanded, its two branches collapse → only root + 2 branches remain visible
        assertFalse(st.sheet.root.collapsed)
        assertEquals(3, st.sheet.root.flattenVisible().size)
        assertTrue(st.sheet.root.children.all { it.collapsed })

        // repeating with the same value is a no-op (no extra undo step)
        st.undo()
        assertFalse(st.sheet.root.children.first().collapsed)
        st.setAllCollapsed(true)
        st.setAllCollapsed(true)
        st.undo()
        assertEquals(6, st.sheet.root.flattenVisible().size)

        st.setAllCollapsed(false)
        assertEquals(6, st.sheet.root.flattenVisible().size)
        assertTrue(st.sheet.root.children.all { !it.collapsed })
    }

    @Test
    fun renameTopicTrimsAndSkipsNoOps() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        val target = st.sheet.root.children[0]
        st.renameTopic(target.id, "  新标题  ")
        assertEquals("新标题", st.sheet.root.findById(target.id)!!.title)
        // unchanged text creates no undo entry
        st.renameTopic(target.id, "新标题")
        st.undo()
        assertEquals(target.title, st.sheet.root.findById(target.id)!!.title)
        // blank input falls back to the placeholder name
        st.renameTopic(target.id, "   ")
        assertEquals(L("未命名"), st.sheet.root.findById(target.id)!!.title)
        // unknown id is ignored
        st.renameTopic("missing", "x")
    }

    @Test
    fun searchJumpWrapsBothDirections() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        val a = st.sheet.root.children[0]
        val b = st.sheet.root.children[1]
        val c = a.children[0]
        val matches = listOf(a.id, b.id, c.id)

        st.select(a.id)
        st.beginSearchJump(matches, forward = true)
        assertEquals(b.id, st.selectedId)
        st.beginSearchJump(matches, forward = true)
        assertEquals(c.id, st.selectedId)
        st.beginSearchJump(matches, forward = true)
        assertEquals(a.id, st.selectedId) // wraps to the first

        st.beginSearchJump(matches, forward = false)
        assertEquals(c.id, st.selectedId) // wraps backwards from the first
        st.beginSearchJump(matches, forward = false)
        assertEquals(b.id, st.selectedId)

        // from a non-match, forward goes to first and backward goes to last
        st.select(st.sheet.root.id)
        st.beginSearchJump(matches, forward = true)
        assertEquals(a.id, st.selectedId)
        st.select(st.sheet.root.id)
        st.beginSearchJump(matches, forward = false)
        assertEquals(c.id, st.selectedId)
    }

    @Test
    fun panelTogglesRespectNarrowWindowAndFocusMode() {
        val st = EditorState(persistEnabled = false)
        assertTrue(st.showOutline && st.showInspector)
        st.narrowWindow = true
        st.hideInspectorPanel()
        assertTrue(st.showOutline)
        assertFalse(st.showInspector)
        // opening the inspector on a narrow window closes the outline
        st.toggleInspectorPanel()
        assertFalse(st.showOutline)
        assertTrue(st.showInspector)
        st.hideInspectorPanel()
        st.toggleOutlinePanel()
        assertTrue(st.showOutline)
        assertFalse(st.showInspector)
        // focus mode remembers the current combination and hides both
        st.toggleFocusMode()
        assertFalse(st.showOutline)
        assertFalse(st.showInspector)
        assertNotNull(st.focusModeRestore)
        // narrow window + remembered (true, true) restores only one panel
        st.focusModeRestore = true to true
        st.toggleFocusMode()
        assertTrue(st.showOutline)
        assertFalse(st.showInspector)
        assertTrue(st.focusModeRestore == null)
        // a manual toggle while in focus mode leaves focus mode
        st.narrowWindow = false
        st.toggleInspectorPanel()
        assertTrue(st.showOutline && st.showInspector)
        st.toggleFocusMode()
        assertFalse(st.showOutline || st.showInspector)
        st.toggleOutlinePanel()
        assertTrue(st.showOutline)
        assertTrue(st.focusModeRestore == null)
        assertTrue(st.outlineWidthDp in EditorState.MIN_PANEL_DP..EditorState.MAX_PANEL_DP)
        assertTrue(st.inspectorWidthDp in EditorState.MIN_PANEL_DP..EditorState.MAX_PANEL_DP)

        // Entering focus mode clears a pending narrow-window restore, so widening the window
        // while in focus mode can never pop a panel open behind the user's back.
        st.narrowWindow = true
        st.showOutline = true
        st.showInspector = false
        st.autoClosedInspector = true
        st.toggleFocusMode()
        assertFalse(st.showOutline || st.showInspector)
        assertFalse(st.autoClosedInspector)
        st.toggleFocusMode()
        assertTrue(st.showOutline && !st.showInspector)
    }

    @Test
    fun uiPrefsRoundTripAndTolerateBadInput() {
        val prefs = com.hellomind.app.state.UiPrefs(
            showOutline = false, showInspector = true,
            outlineWidthDp = 300f, inspectorWidthDp = 340f, lastExportExt = "pdf"
        )
        val text = com.hellomind.app.state.UiPrefsCodec.encode(prefs)
        assertEquals(prefs, com.hellomind.app.state.UiPrefsCodec.decode(text))
        assertEquals(null, com.hellomind.app.state.UiPrefsCodec.decode("not json"))
        // older/unknown fields must not break decoding
        val partial = com.hellomind.app.state.UiPrefsCodec.decode("""{"showOutline":false,"future":1}""")
        assertEquals(false, partial?.showOutline)
        assertEquals(null, partial?.lastExportExt)
    }

    @Test
    fun savedStatusTimestampLifecycle() {
        val st = EditorState(persistEnabled = false)
        assertEquals(null, st.savedAt)
        assertFalse(st.savedToFile)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        assertNotNull(st.savedAt)
        assertFalse(st.dirty)
        assertTrue(st.savedToFile)
        st.toggleBold()
        assertTrue(st.dirty)
        assertFalse(st.savedToFile)
        st.markSaved("plan.hmm")
        assertNotNull(st.savedAt)
        assertFalse(st.dirty)
        assertTrue(st.savedToFile)
        // A brand-new blank map is clean but has never been written to disk: it must not claim "saved".
        st.newBlank()
        assertEquals(null, st.savedAt)
        assertFalse(st.dirty)
        assertFalse(st.savedToFile)
        st.fromTemplate(Templates.all.first())
        assertEquals(null, st.savedAt)
        assertFalse(st.savedToFile)
    }

    @Test
    fun noOpTopicEditsKeepRedoAndCleanState() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        st.select(st.sheet.root.id)
        st.toggleBold() // real edit
        assertTrue(st.canUndo)
        st.undo()
        assertTrue(st.canRedo)
        assertFalse(st.dirty)
        // Leaving the inspector title field untouched must not create a phantom undo step,
        // mark the document dirty, or wipe the redo stack.
        st.finishTitleSession()
        assertEquals(0, st.undoStack.size)
        assertTrue(st.canRedo)
        assertFalse(st.dirty)
        // Re-applying default style / same task progress / same priority are no-ops too.
        val leaf = st.sheet.root.children[0].children[0].id
        st.select(leaf)
        st.resetStyle() // leaf has no custom style
        assertEquals(0, st.undoStack.size)
        st.addLabel("标签A")
        st.undo()
        assertEquals(0, st.undoStack.size)
        st.toggleTask() // real change: TaskInfo(0, 0)
        assertEquals(1, st.undoStack.size)
        st.setTaskProgress(0) // TaskInfo(0, 0) is already the current value
        assertEquals(1, st.undoStack.size)
        st.setTaskPriority(0) // already 0
        assertEquals(1, st.undoStack.size)
    }

    @Test
    fun destructiveToastsOfferWorkingUndoActions() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        val child = st.sheet.root.children[0]
        val before = st.sheet.root.countAll()

        st.select(child.id)
        st.deleteSelected()
        assertEquals(before - child.countAll(), st.sheet.root.countAll())
        assertEquals(L("撤销"), st.toastActionLabel)
        st.toastAction?.invoke()
        assertEquals(before, st.sheet.root.countAll())

        val labeled = st.sheet.root.children[1]
        st.select(labeled.id)
        st.addLabel("待删除")
        assertTrue("待删除" in st.selected!!.labels)
        st.removeLabel("待删除")
        assertFalse("待删除" in st.selected!!.labels)
        st.toastAction?.invoke()
        assertTrue("待删除" in st.selected!!.labels)
    }

    @Test
    fun panelRecoverySearchStepAndPrefsSanitization() {
        val st = EditorState(persistEnabled = false)
        st.toggleFocusMode()
        assertNotNull(st.focusModeRestore)
        assertTrue(st.exitFocusModeIfActive())
        assertEquals(null, st.focusModeRestore)
        assertFalse(st.exitFocusModeIfActive())

        st.narrowWindow = true
        st.autoClosedInspector = true
        st.showInspector = false
        st.restoreAutoClosedInspector()
        assertTrue(st.showInspector)
        assertFalse(st.autoClosedInspector)
        assertFalse(st.showOutline)

        assertEquals(0, st.searchStepToken)
        st.requestSearchStep(false)
        assertEquals(1, st.searchStepToken)
        assertFalse(st.searchStepForward)

        val bad = com.hellomind.app.state.UiPrefsCodec.decode(
            """{"outlineWidthDp":99999,"inspectorWidthDp":-5,"lastExportExt":"PNG"}"""
        )
        assertNotNull(bad)
        assertEquals(EditorState.MAX_PANEL_DP, bad.outlineWidthDp)
        assertEquals(EditorState.MIN_PANEL_DP, bad.inspectorWidthDp)
        assertEquals("png", bad.lastExportExt)
    }

    @Test
    fun recentFilesAndLastDirectoryDedupeAndCap() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())), path = "C:\\docs\\plan.hmm")
        assertEquals("C:\\docs", st.lastDir)
        assertEquals(1, st.recentFiles.size)
        assertEquals("plan.hmm", st.recentFiles.first().name)
        st.addRecent("notes.xmind", "D:\\work\\notes.xmind", "Notes")
        assertEquals("D:\\work", st.lastDir)
        assertEquals(2, st.recentFiles.size)
        // Re-opening the first file moves it to the top instead of duplicating.
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())), path = "C:\\docs\\plan.hmm")
        assertEquals(2, st.recentFiles.size)
        assertEquals("plan.hmm", st.recentFiles.first().name)
        // Missing paths are pruned, and the list never exceeds the cap.
        st.removeRecent("C:\\docs\\plan.hmm")
        assertEquals(1, st.recentFiles.size)
        repeat(20) { i -> st.addRecent("f$i.hmm", "C:\\tmp\\f$i.hmm", "F$i") }
        assertEquals(com.hellomind.app.state.UiPrefsCodec.MAX_RECENT, st.recentFiles.size)
        st.clearRecentFiles()
        assertTrue(st.recentFiles.isEmpty())
    }

    @Test
    fun chromeThemeToggleAndAutoFollow() {
        val st = EditorState(persistEnabled = false)
        assertEquals("auto", st.chromeTheme)
        assertFalse(st.effectiveDarkChrome())

        st.openDoc("night.hmm", MindMapDoc(sheets = listOf(sampleSheet().copy(themeId = "midnight"))))
        assertTrue(st.effectiveDarkChrome())
        st.toggleChromeTheme()
        assertEquals("light", st.chromeTheme)
        assertFalse(st.effectiveDarkChrome())
        st.toggleChromeTheme()
        assertEquals("dark", st.chromeTheme)
        assertTrue(st.effectiveDarkChrome())
        st.restoreAutoChromeTheme()
        assertEquals("auto", st.chromeTheme)
        assertTrue(st.effectiveDarkChrome())
        st.discardToHome()
        assertFalse(st.effectiveDarkChrome())
    }

    @Test
    fun fitSelectedRequiresSelectionAndBumpsToken() {
        val st = EditorState(persistEnabled = false)
        st.selectedId = null
        st.requestFitSelected()
        assertEquals(0, st.fitSelectedToken)
        assertEquals(L("请先选择一个主题，再适应选中分支"), st.toast)
        val child = st.sheet.root.children.first()
        st.select(child.id)
        st.requestFitSelected()
        assertEquals(1, st.fitSelectedToken)
    }

    @Test
    fun preferencesRoundTripChromeAndRecents() {
        val prefs = com.hellomind.app.state.UiPrefs(
            chromeTheme = "dark",
            lastDir = "C:\\docs",
            recentFiles = listOf(com.hellomind.app.state.RecentFile("a.hmm", "C:\\docs\\a.hmm", "Plan", 123L))
        )
        val decoded = com.hellomind.app.state.UiPrefsCodec.decode(com.hellomind.app.state.UiPrefsCodec.encode(prefs))
        assertEquals(prefs, decoded)
        val bad = com.hellomind.app.state.UiPrefsCodec.decode(
            """{"chromeTheme":"neon","recentFiles":[{"name":"a","path":""},{"name":"b","path":"C:\\b.hmm"}]}"""
        )
        assertEquals(null, bad?.chromeTheme)
        assertEquals(1, bad?.recentFiles?.size)
        assertEquals("C:\\b.hmm", bad?.recentFiles?.first()?.path)
    }

    @Test
    fun parseHexColorRejectsMalformedInput() {
        assertEquals(0xFFAABBCCL, parseHexColor("#AABBCC"))
        assertEquals(0xFFAABBCCL, parseHexColor("aabbcc"))
        assertEquals(0x80AABBCCL, parseHexColor("#80AABBCC"))
        assertEquals(null, parseHexColor("#GGGGGG"))
        assertEquals(null, parseHexColor("#12345"))
        assertEquals(null, parseHexColor("123456789"))
        assertEquals(null, parseHexColor(""))
    }

    @Test
    fun formatSubstitutesInSinglePass() {
        assertEquals("{1}-x", I18n.format("{0}-{1}", "{1}", "x"))
        assertEquals("值 a{1}b", I18n.format("值 {0}", "a{1}b", "c"))
        assertEquals("原样 {x}", I18n.format("原样 {x}", "a"))
    }

    @Test
    fun emptySheetsAreRejected() {
        assertFailsWith<IllegalArgumentException> { DocCodec.decodeFromString("""{"sheets":[]}""") }
    }

    @Test
    fun pruneDanglingRelationsDropsMissingTargetsAndReturnsSameWhenClean() {
        val root = topic(
            title = "根",
            children = listOf(topic(id = "ta", title = "A"), topic(id = "tb", title = "B"))
        )
        val sheet = Sheet(
            id = "s1", title = "测试", root = root,
            relationships = listOf(
                Relationship("r1", "ta", "missing", "坏"),
                Relationship("r2", "ta", "tb", "好")
            ),
            summaries = listOf(
                Summary("s1", listOf("ta", "missing")),
                Summary("s2", listOf("missing"))
            ),
            boundaries = listOf(
                Boundary("b1", listOf("tb", "missing")),
                Boundary("b2", listOf("missing"))
            )
        )
        val pruned = sheet.pruneDanglingRelations()
        assertEquals(listOf("r2"), pruned.relationships.map { it.id })
        assertEquals(listOf("s1"), pruned.summaries.map { it.id })
        assertEquals(listOf("ta"), pruned.summaries.first().topics)
        assertEquals(listOf("b1"), pruned.boundaries.map { it.id })
        assertEquals(listOf("tb"), pruned.boundaries.first().topics)

        val clean = sheet.copy(relationships = listOf(Relationship("r", "ta", "tb")), summaries = emptyList(), boundaries = emptyList())
        assertTrue(clean.pruneDanglingRelations() === clean)
    }

    @Test
    fun collapsingHidesSelectionMovesItToCollapsedParent() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        val branch = st.sheet.root.children.first()
        val leaf = branch.children.first()
        st.select(leaf.id)
        st.toggleCollapse(branch.id)
        assertTrue(st.sheet.root.findById(branch.id)!!.collapsed)
        assertEquals(branch.id, st.selectedId)
        st.toggleCollapse(branch.id)
        assertFalse(st.sheet.root.findById(branch.id)!!.collapsed)
        assertEquals(branch.id, st.selectedId)
    }

    @Test
    fun addLabelRejectsDuplicatesAndBlankWithoutSideEffects() {
        val st = EditorState(persistEnabled = false)
        st.openDoc("plan.hmm", MindMapDoc(sheets = listOf(sampleSheet())))
        val branch = st.sheet.root.children.first()
        st.select(branch.id)
        assertTrue(st.addLabel("新标签"))
        assertFalse(st.addLabel("新标签"))
        assertFalse(st.addLabel("   "))
        assertEquals(listOf("重点", "新标签"), st.sheet.root.findById(branch.id)!!.labels)
        st.select(null)
        assertFalse(st.addLabel("无选中"))
    }

    @Test
    fun xmindWritesNormalWeightAndCurrentVersion() {
        val base = sampleSheet()
        val doc = MindMapDoc(sheets = listOf(base.copy(root = base.root.copy(style = TopicStyle(bold = false)))))
        val bytes = XmindCodec.export(doc)
        val meta = com.hellomind.app.platform.ZipCodec.unzip(bytes)["metadata.json"]!!.decodeToString()
        assertTrue(meta.contains("\"version\":\"0.1.5\""), meta)
        val back = XmindCodec.importChecked(bytes)
        assertEquals(false, back.sheets.first().root.style?.bold)
    }

    @Test
    fun freemindPreservesNotesEntitiesAndEmoji() {
        val sheet = Sheet(
            id = "s1", title = "T",
            root = topic(title = "根 😀", note = "第一行\n第二行 & <x>")
        )
        val back = TextCodec.importFreeMind(TextCodec.exportFreeMind(sheet))
        assertEquals("根 😀", back.root.title)
        assertEquals("第一行\n第二行 & <x>", back.root.note)

        val parsed = TextCodec.importFreeMind(
            """<map version="1.0.1"><node TEXT="根 &#128512; &amp; &lt;x&gt;" ID="ID_1" _note="第一行&#10;第二行 &amp; 😀"/></map>"""
        )
        assertEquals("根 😀 & <x>", parsed.root.title)
        assertEquals("第一行\n第二行 & 😀", parsed.root.note)
    }

    @Test
    fun fishboneBoundsContainNodesAndDecor() {
        val sheet = Sheet(
            id = "s1", title = "鱼骨",
            root = topic(title = "中心", children = listOf(topic(title = "原因一"), topic(title = "原因二"), topic(title = "原因三"))),
            structure = StructureType.FISHBONE
        )
        val layout = MapLayoutEngine.layout(sheet)
        val b = layout.bounds
        assertTrue(layout.nodes.isNotEmpty())
        for (n in layout.nodes) {
            assertTrue(b.x <= n.x && b.right >= n.x + n.w, "node out of bounds: $n in $b")
            assertTrue(b.y <= n.y && b.bottom >= n.y + n.h, "node out of bounds: $n in $b")
        }
        assertTrue(layout.decor.isNotEmpty())
        for (d in layout.decor) {
            assertTrue(b.x <= minOf(d.x1, d.x2) + 0.01f && b.right >= maxOf(d.x1, d.x2) - 0.01f, "decor X out of bounds: $d in $b")
            assertTrue(b.y <= minOf(d.y1, d.y2) + 0.01f && b.bottom >= maxOf(d.y1, d.y2) - 0.01f, "decor Y out of bounds: $d in $b")
        }
    }
}
