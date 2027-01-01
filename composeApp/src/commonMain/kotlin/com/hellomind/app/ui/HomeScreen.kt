package com.hellomind.app.ui

import com.hellomind.app.i18n.I18n
import com.hellomind.app.i18n.L

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.platform.nowMillis
import com.hellomind.app.platform.openUrl
import com.hellomind.app.render.drawMapThumbnail
import com.hellomind.app.state.EditorState
import com.hellomind.app.state.RecentFile

@Composable
fun HomeScreen(
    state: EditorState,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onImport: () -> Unit,
    onTemplate: (TemplateInfo) -> Unit,
    onRecent: (RecentFile) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val narrow = maxWidth < 760.dp
        val veryNarrow = maxWidth < 560.dp
        val hPad = if (narrow) 16.dp else 26.dp
        val gridCols = when {
            maxWidth < 620.dp -> 1
            maxWidth < 1040.dp -> 2
            else -> 3
        }
        val recentCols = when {
            maxWidth < 680.dp -> 1
            maxWidth < 1080.dp -> 2
            else -> 3
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            // ------------- header -------------
            val dark = state.effectiveDarkChrome()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad).padding(top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogoMark(size = if (veryNarrow) 30.dp else 34.dp)
                if (!veryNarrow) {
                    HSpace(10.dp)
                    Wordmark(size = 22.sp)
                }
                Spacer(Modifier.weight(1f))
                HoverTip(L("快捷键与操作帮助（?）")) {
                    ToolButton(
                        label = if (veryNarrow) "?" else L("快捷键"),
                        icon = if (veryNarrow) null else "?",
                        onClick = { state.showShortcuts = true }
                    )
                }
                HSpace(if (veryNarrow) 2.dp else 4.dp)
                HoverTip(L("切换浅色 / 深色界面（Ctrl+Shift+D）")) {
                    ToolButton(
                        label = if (veryNarrow) "◐" else (if (dark) L("浅色") else L("深色")),
                        icon = if (veryNarrow) null else (if (dark) "☀" else "☾"),
                        onClick = { state.toggleChromeTheme() }
                    )
                }
                HSpace(if (veryNarrow) 2.dp else 4.dp)
                HoverTip(L("切换界面语言")) {
                    ToolButton(
                        label = if (veryNarrow) "文" else L("语言"),
                        icon = if (veryNarrow) null else "文A",
                        onClick = { state.showLanguage = true }
                    )
                }
                HSpace(if (veryNarrow) 2.dp else 4.dp)
                ToolButton(if (veryNarrow) L("导入") else L("导入文件"), onClick = onImport)
                HSpace(if (veryNarrow) 2.dp else 4.dp)
                ToolButton(L("关于"), onClick = { state.showAbout = true })
            }

            // ------------- hero -------------
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4F46E5), Color(0xFF6D5DF6), Color(0xFF9B6BFF)),
                            start = androidx.compose.ui.geometry.Offset(0f, 0f),
                            end = androidx.compose.ui.geometry.Offset(1400f, 800f)
                        )
                    )
            ) {
                // soft decorative circles
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Color.White.copy(alpha = 0.07f), radius = size.minDimension * 0.55f, center = androidx.compose.ui.geometry.Offset(size.width * 0.88f, size.height * 0.08f))
                    drawCircle(Color(0xFFFF7A59).copy(alpha = 0.16f), radius = size.minDimension * 0.30f, center = androidx.compose.ui.geometry.Offset(size.width * 0.06f, size.height * 0.96f))
                }
                if (!narrow) {
                    Row(Modifier.fillMaxWidth().padding(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        HeroText(state, onNew, onOpen, Modifier.weight(1.02f))
                        HSpace(28.dp)
                        HeroPreview(Modifier.weight(0.98f).height(270.dp))
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(26.dp)) {
                        HeroText(state, onNew, onOpen, Modifier.fillMaxWidth())
                        VSpace(20.dp)
                        HeroPreview(Modifier.fillMaxWidth().height(200.dp))
                    }
                }
            }

            VSpace(22.dp)

            // ------------- recent files -------------
            if (state.recentFiles.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = hPad)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(L("最近打开"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(L("点击卡片直接回到上次的导图"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ToolButton(L("清空"), onClick = { state.clearRecentFiles() })
                    }
                    VSpace(10.dp)
                    state.recentFiles.chunked(recentCols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { entry ->
                                RecentCard(entry, Modifier.weight(1f)) { onRecent(entry) }
                            }
                            repeat(recentCols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        VSpace(10.dp)
                    }
                }
            }

            VSpace(14.dp)

            // ------------- features -------------
            Column(Modifier.fillMaxWidth().padding(horizontal = hPad)) {
                Text(L("为清晰思考而设计"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                VSpace(12.dp)
                val features = listOf(
                    Triple(L("8 种结构"), L("思维导图、逻辑图、组织架构、树形表格、时间轴、鱼骨图、括号图……一键切换"), Brand.Indigo),
                    Triple(L("{0} 套主题", Themes.all.size), L("从极光到星河，一键换肤，配色克制、层次分明"), Brand.Violet),
                    Triple(L("{0} 套模板", Templates.all.size), L("会议纪要、项目计划、读书笔记、SWOT、OKR、复盘……开箱即用"), Brand.Coral),
                    Triple(L("与 XMind 互通"), L("支持导入与导出 .xmind，以及 Markdown、OPML、FreeMind、PNG / JPEG / SVG / PDF"), Brand.Teal)
                )
                features.chunked(if (narrow) 1 else 2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (title, desc, color) ->
                            SoftCard(Modifier.weight(1f)) {
                                Dot(color, 10.dp)
                                VSpace(8.dp)
                                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                VSpace(4.dp)
                                Text(desc, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    VSpace(12.dp)
                }
            }

            VSpace(14.dp)

            // ------------- templates -------------
            Row(
                Modifier.fillMaxWidth().padding(horizontal = hPad),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(L("精选模板"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(L("按分类、关键词和空白/示例筛选，双击卡片或点击「使用此模板」开始创作"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToolButton(L("查看全部 {0} 套 →", Templates.all.size), onClick = { state.showTemplates = true }, accent = Brand.Indigo)
            }
            VSpace(12.dp)
            // Show a small curated set on the home page; the full catalog lives in the template
            // center (55 templates × 10 languages would be wasteful to lay out eagerly here).
            Column(Modifier.fillMaxWidth().padding(horizontal = hPad)) {
                Templates.featured.chunked(gridCols).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { t: TemplateInfo ->
                            TemplateCard(t, modifier = Modifier.weight(1f), onApply = { onTemplate(t) })
                        }
                        repeat(gridCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    VSpace(14.dp)
                }
            }

            // ------------- footer -------------
            val clipboard = LocalClipboardManager.current
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    L("HelloMind · Apache-2.0 开源许可 · 无账号 · 无广告 · 完全离线"),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VSpace(4.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FooterLink(APP_REPO_URL) {
                        if (!openUrl(APP_REPO_URL)) {
                            clipboard.setText(AnnotatedString(APP_REPO_URL))
                            state.toast(L("未能打开浏览器，已复制仓库地址：{0}", APP_REPO_URL))
                        }
                    }
                    Text("  ·  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FooterLink(APP_CONTACT_EMAIL) {
                        if (!openUrl("mailto:$APP_CONTACT_EMAIL")) {
                            clipboard.setText(AnnotatedString(APP_CONTACT_EMAIL))
                            state.toast(L("未能打开邮件程序，已复制邮箱：{0}", APP_CONTACT_EMAIL))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentCard(entry: RecentFile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    val (badge, color) = when (ext) {
        "xmind" -> "X" to Brand.Coral
        "md", "markdown", "txt" -> "M" to Brand.Teal
        "opml" -> "O" to Brand.Amber
        "mm" -> "F" to Brand.Violet
        else -> "H" to Brand.Indigo
    }
    SoftCard(
        modifier = modifier,
        padding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(11.dp))
                    .background(color.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Text(badge, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            HSpace(10.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title.ifBlank { entry.name },
                    fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    entry.name,
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val dir = entry.path.let { p ->
                    val cut = maxOf(p.lastIndexOf('/'), p.lastIndexOf('\\'))
                    if (cut > 0) p.substring(0, cut) else p
                }
                Text(
                    "${relativeTime(entry.openedAt)} · $dir",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun relativeTime(at: Long): String {
    if (at <= 0L) return L("最近")
    val d = (nowMillis() - at).coerceAtLeast(0L)
    return when {
        d < 60_000L -> L("刚刚")
        d < 3_600_000L -> L("{0} 分钟前", d / 60_000L)
        d < 86_400_000L -> L("{0} 小时前", d / 3_600_000L)
        else -> L("{0} 天前", d / 86_400_000L)
    }
}

@Composable
private fun FooterLink(text: String, onClick: () -> Unit) {
    Text(
        text, fontSize = 11.sp, color = Brand.Indigo,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onClick() }.padding(horizontal = 3.dp, vertical = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroText(state: EditorState, onNew: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Dot(Color(0xFF6EE7B7), 6.dp)
            HSpace(6.dp)
            Text(L("开源 · 离线 · Windows & Android · Apache-2.0"), color = Color.White.copy(alpha = 0.92f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        VSpace(16.dp)
        Text(
            L("把想法，画成\n清晰的结构"),
            fontSize = 36.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = (-0.8).sp
        )
        VSpace(12.dp)
        Text(
            L("HelloMind 是一款免费、完全离线的思维导图软件。\n自研布局与渲染引擎，支持 8 种结构、{1} 套主题、{0} 套模板，可与 XMind、Markdown、OPML、FreeMind 文件自由互通。", Templates.all.size, Themes.all.size),
            fontSize = 13.5.sp, lineHeight = 22.sp, color = Color.White.copy(alpha = 0.86f)
        )
        VSpace(22.dp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .clickable { onNew() }.padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text(L("＋ 新建空白导图"), color = Brand.IndigoDeep, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(L("打开文件"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { state.showTemplates = true }.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(L("浏览模板"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        VSpace(18.dp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(L("8 种结构"), L("{0} 套主题", Themes.all.size), L("{0} 套模板", Templates.all.size), L(".xmind 导入导出")).forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(Color.White.copy(alpha = 0.7f), 4.dp)
                    HSpace(5.dp)
                    Text(s, color = Color.White.copy(alpha = 0.78f), fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
private fun HeroPreview(modifier: Modifier = Modifier) {
    val layout = remember(I18n.current) { TemplatePreviewCache.showcaseLayout }
    val theme = remember { Themes.byId(Templates.byId("welcome")?.themeId ?: "aurora") }
    val measurer = rememberTextMeasurer()
    Box(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(10.dp)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawMapThumbnail(layout, theme, measurer, Rect(0f, 0f, size.width, size.height))
        }
    }
}