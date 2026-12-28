package com.hellomind.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.model.toColor
import com.hellomind.app.render.drawMapThumbnail
import com.hellomind.app.state.EditorState

@Composable
fun TemplateCard(template: TemplateInfo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val layout = remember(template.id) { MapLayoutEngine.layout(template.build()) }
    val theme = Themes.byId(template.themeId)
    val measurer = rememberTextMeasurer()
    SoftCard(modifier, padding = PaddingValues(0.dp), onClick = onClick) {
        Box(
            Modifier.fillMaxWidth().height(128.dp)
                .background(theme.bg.toColor())
                .padding(10.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawMapThumbnail(layout, theme, measurer, Rect(0f, 0f, size.width, size.height))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    template.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier.clip(RoundedCornerShape(7.dp)).background(Brand.Indigo.copy(alpha = 0.1f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(template.category, fontSize = 10.sp, color = Brand.Indigo, fontWeight = FontWeight.SemiBold)
                }
            }
            VSpace(4.dp)
            Text(
                template.desc, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TemplatePickerDialog(state: EditorState) {
    if (!state.showTemplates) return
    Dialog(
        onDismissRequest = { state.showTemplates = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth(0.93f).fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("模板中心", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "${Templates.all.size} 套内置模板 · 点击任意模板立即开始创作",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ToolButton("关闭", onClick = { state.showTemplates = false })
            }
            VSpace(14.dp)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(210.dp),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(Templates.all, key = { it.id }) { t ->
                    TemplateCard(t, modifier = Modifier.fillMaxWidth()) { state.fromTemplate(t) }
                }
            }
        }
    }
}

@Composable
fun AboutDialog(state: EditorState) {
    if (!state.showAbout) return
    Dialog(onDismissRequest = { state.showAbout = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(440.dp).clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LogoMark(size = 72.dp)
            VSpace(12.dp)
            Wordmark(size = 26.sp)
            Text("v0.1.0 · Apache-2.0 开源许可", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(14.dp)
            Text(
                "一款免费、完全离线、注重设计感的开源思维导图。\n支持 8 种结构、10 套主题、${Templates.all.size} 套模板，并可与 XMind、Markdown、OPML、FreeMind 文件互通。",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp
            )
            VSpace(14.dp)
            listOf(
                "Kotlin Multiplatform + Compose Multiplatform",
                "Windows 桌面与 Android 同源",
                "无账号、无广告、无网络请求",
                "github.com/looomix/HelloMind"
            ).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(Brand.Violet, 6.dp)
                    HSpace(8.dp)
                    Text(line, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            VSpace(16.dp)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Indigo)
                    .clickable { state.showAbout = false }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("好的，继续创作", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun RenameDialog(state: EditorState, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(state.sheet.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名导图", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            SoftTextField(
                value = draft, onValueChange = { draft = it }, placeholder = "导图名称",
                modifier = Modifier.fillMaxWidth(), onEnter = {
                    state.setSheetTitle(draft.trim().ifEmpty { "未命名导图" })
                    onDismiss()
                }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                state.setSheetTitle(draft.trim().ifEmpty { "未命名导图" })
                onDismiss()
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
