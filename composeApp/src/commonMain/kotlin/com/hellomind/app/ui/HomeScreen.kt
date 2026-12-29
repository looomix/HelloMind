package com.hellomind.app.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.platform.openUrl
import com.hellomind.app.render.drawMapThumbnail
import com.hellomind.app.state.EditorState

@Composable
fun HomeScreen(
    state: EditorState,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onImport: () -> Unit,
    onTemplate: (TemplateInfo) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val narrow = maxWidth < 760.dp
        val gridCols = when {
            maxWidth < 620.dp -> 1
            maxWidth < 1040.dp -> 2
            else -> 3
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        ) {
            // ------------- header -------------
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp).padding(top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LogoMark(size = 34.dp)
                HSpace(10.dp)
                Wordmark(size = 22.sp)
                Spacer(Modifier.weight(1f))
                ToolButton("导入文件", onClick = onImport)
                HSpace(4.dp)
                ToolButton("关于", onClick = { state.showAbout = true })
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

            VSpace(26.dp)

            // ------------- features -------------
            Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp)) {
                Text("为清晰思考而设计", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                VSpace(12.dp)
                val features = listOf(
                    Triple("8 种结构", "思维导图、逻辑图、组织架构、树形表格、时间轴、鱼骨图、括号图……一键切换", Brand.Indigo),
                    Triple("10 套主题", "从极光到午夜霓虹，一键换肤，配色克制、层次分明", Brand.Violet),
                    Triple("${Templates.all.size} 套模板", "会议纪要、项目计划、读书笔记、SWOT、OKR、复盘……开箱即用", Brand.Coral),
                    Triple("与 XMind 互通", "支持导入与导出 .xmind，以及 Markdown、OPML、FreeMind、PNG / JPEG / SVG / PDF", Brand.Teal)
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
                Modifier.fillMaxWidth().padding(horizontal = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("内置模板", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("悬停预览，双击卡片或点击「使用此模板」开始创作", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToolButton("查看全部 ${Templates.all.size} 套 →", onClick = { state.showTemplates = true }, accent = Brand.Indigo)
            }
            VSpace(12.dp)
            // Render the first couple of rows eagerly and the rest in a lazy grid to keep the
            // first frame light.
            Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp)) {
                Templates.all.chunked(gridCols).forEach { row ->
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
                    "HelloMind · Apache-2.0 开源许可 · 无账号 · 无广告 · 完全离线",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VSpace(4.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FooterLink(APP_REPO_URL) {
                        if (!openUrl(APP_REPO_URL)) {
                            clipboard.setText(AnnotatedString(APP_REPO_URL))
                            state.toast("未能打开浏览器，已复制仓库地址：$APP_REPO_URL")
                        }
                    }
                    Text("  ·  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FooterLink(APP_CONTACT_EMAIL) {
                        if (!openUrl("mailto:$APP_CONTACT_EMAIL")) {
                            clipboard.setText(AnnotatedString(APP_CONTACT_EMAIL))
                            state.toast("未能打开邮件程序，已复制邮箱：$APP_CONTACT_EMAIL")
                        }
                    }
                }
            }
        }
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
            Text("开源 · 离线 · Windows & Android · Apache-2.0", color = Color.White.copy(alpha = 0.92f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        VSpace(16.dp)
        Text(
            "把想法，画成\n清晰的结构",
            fontSize = 36.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = (-0.8).sp
        )
        VSpace(12.dp)
        Text(
            "HelloMind 是一款免费、完全离线的思维导图软件。\n自研布局与渲染引擎，支持 8 种结构、10 套主题、${Templates.all.size} 套模板，可与 XMind、Markdown、OPML、FreeMind 文件自由互通。",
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
                Text("＋ 新建空白导图", color = Brand.IndigoDeep, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("打开文件", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { state.showTemplates = true }.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("浏览模板", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        VSpace(18.dp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("8 种结构", "10 套主题", "${Templates.all.size} 套模板", ".xmind 导入导出").forEach { s ->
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
    val sheet = remember { Templates.showcase() }
    val layout = remember { TemplatePreviewCache.showcaseLayout }
    val theme = remember { Themes.byId(sheet.themeId) }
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