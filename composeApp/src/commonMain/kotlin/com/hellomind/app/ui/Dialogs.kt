package com.hellomind.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hellomind.app.AppController
import com.hellomind.app.i18n.AppLanguage
import com.hellomind.app.i18n.I18n
import com.hellomind.app.i18n.L
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapLayoutEngine
import com.hellomind.app.model.TEMPLATE_CATEGORIES
import com.hellomind.app.model.TemplateInfo
import com.hellomind.app.model.TemplateVariant
import com.hellomind.app.model.Templates
import com.hellomind.app.model.Themes
import com.hellomind.app.model.toColor
import com.hellomind.app.platform.openUrl
import com.hellomind.app.render.drawMapThumbnail
import kotlinx.coroutines.delay

const val APP_REPO_URL = "https://github.com/looomix/HelloMind"
const val APP_CONTACT_EMAIL = "wu011111@gmail.com"

/** Template previews are laid out once per UI language instead of on every recomposition. */
object TemplatePreviewCache {
    private var cachedLanguage: AppLanguage? = null
    private val layouts = mutableMapOf<String, MapLayout>()
    private var showcaseCached: MapLayout? = null

    private fun ensureLanguage() {
        if (cachedLanguage != I18n.current) {
            cachedLanguage = I18n.current
            layouts.clear()
            showcaseCached = null
        }
    }

    fun layoutOf(t: TemplateInfo): MapLayout {
        ensureLanguage()
        return layouts.getOrPut(t.id) { MapLayoutEngine.layout(t.build()) }
    }

    fun topicCountOf(t: TemplateInfo): Int = layoutOf(t).nodes.size

    val showcaseLayout: MapLayout
        get() {
            ensureLanguage()
            return showcaseCached ?: MapLayoutEngine.layout(Templates.showcase()).also { showcaseCached = it }
        }
}

/**
 * Template card with an inline live preview. A single click only hovers (previews the card with a
 * slight lift); applying a template requires a double-click or the explicit L("使用此模板") button so
 * it can never happen by an accidental click. The button is always visible (touch devices have no
 * hover), and the heart toggles a local favorite without creating the template.
 */
@Composable
fun TemplateCard(
    template: TemplateInfo,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onApply: () -> Unit
) {
    val layout = remember(template.id, I18n.current) { TemplatePreviewCache.layoutOf(template) }
    val theme = Themes.byId(template.themeId)
    val measurer = rememberTextMeasurer()
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scale by animateFloatAsState(
        targetValue = if (hovered) 1.02f else 1f,
        animationSpec = tween(140), label = "tplScale"
    )
    SoftCard(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .hoverable(interaction)
            .pointerInput(template.id) {
                detectTapGestures(onDoubleTap = { onApply() })
            },
        padding = PaddingValues(0.dp),
        borderColor = if (hovered) Brand.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    ) {
        Box(
            Modifier.fillMaxWidth().height(128.dp)
                .background(theme.bg.toColor())
                .padding(10.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawMapThumbnail(layout, theme, measurer, Rect(0f, 0f, size.width, size.height))
            }
            if (onToggleFavorite != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.90f))
                        .clickable { onToggleFavorite() }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (favorite) "♥" else "♡",
                        fontSize = 14.sp,
                        color = if (favorite) Brand.Coral else Brand.Ink.copy(alpha = 0.62f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                template.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            VSpace(5.dp)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TemplateBadge(template.category, Brand.Indigo)
                TemplateBadge(L(template.variant.labelKey), if (template.variant == TemplateVariant.BLANK) Brand.Violet else Brand.Coral)
                TemplateBadge(template.structure.label, Brand.Teal)
            }
            VSpace(6.dp)
            Text(
                template.desc, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp
            )
            VSpace(8.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    L("{0} 个主题", TemplatePreviewCache.topicCountOf(template)),
                    fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                val btnShape = RoundedCornerShape(9.dp)
                Box(
                    Modifier
                        .clip(btnShape)
                        .background(if (hovered) Brand.Indigo else Brand.Indigo.copy(alpha = 0.10f))
                        .clickable { onApply() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        L("使用此模板"),
                        fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (hovered) Color.White else Brand.Indigo
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateBadge(text: String, color: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = 0.11f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun TemplateCategoryRow(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (selected) Brand.Indigo.copy(alpha = 0.12f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) Brand.Indigo else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        Text(
            count.toString(), fontSize = 11.sp,
            color = if (selected) Brand.Indigo else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun TemplatePickerDialog(state: com.hellomind.app.state.EditorState, onPick: (TemplateInfo) -> Unit) {
    if (!state.showTemplates) return
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("全部") }
    var variantFilter by remember { mutableStateOf("全部") }

    val all = Templates.all
    val recentTemplates = remember(state.recentTemplates, I18n.current) {
        state.recentTemplates.mapNotNull { id -> all.firstOrNull { it.id == id } }
    }
    val favoriteTemplates = remember(state.favoriteTemplates, I18n.current) {
        all.filter { it.id in state.favoriteTemplates }
    }
    val categoryBase = when (category) {
        "最近使用" -> recentTemplates
        "我的收藏" -> favoriteTemplates
        "全部" -> all
        else -> all.filter { it.categoryKey == category }
    }
    val q = query.trim().lowercase()
    val filtered = categoryBase.filter { t ->
        val variantMatches = variantFilter == "全部" ||
            (variantFilter == "示例模板" && t.variant == TemplateVariant.EXAMPLE) ||
            (variantFilter == "空白模板" && t.variant == TemplateVariant.BLANK)
        val textMatches = q.isEmpty() || listOf(
            t.name, t.desc, t.category, t.categoryKey, t.structure.label, L(t.variant.labelKey), t.id,
            t.nameKey, t.descKey, t.keywords.joinToString(" ")
        ).any { it.lowercase().contains(q) }
        variantMatches && textMatches
    }
    val resetFilters = {
        query = ""
        variantFilter = "全部"
        category = "全部"
    }

    Dialog(
        onDismissRequest = { state.showTemplates = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            val wide = maxWidth >= 760.dp
            val railItems = listOf(
                Triple("全部", L("全部模板"), all.size),
                Triple("最近使用", L("最近使用"), recentTemplates.size),
                Triple("我的收藏", L("我的收藏"), favoriteTemplates.size)
            ) + TEMPLATE_CATEGORIES.map { key ->
                Triple(key, L(key), all.count { it.categoryKey == key })
            }
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L("模板中心"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            L("{0} 套模板 · 按分类、结构、关键词筛选；收藏与最近使用仅保存在本机", all.size),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ToolButton(L("关闭"), onClick = { state.showTemplates = false })
                }
                VSpace(12.dp)

                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(
                            Modifier.width(178.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                        ) {
                            railItems.forEach { (key, label, count) ->
                                TemplateCategoryRow(label, count, category == key) { category = key }
                            }
                        }
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            TemplateFiltersAndGrid(
                                query = query, onQueryChange = { query = it },
                                variantFilter = variantFilter, onVariantChange = { variantFilter = it },
                                filtered = filtered, state = state, onPick = onPick,
                                onReset = resetFilters
                            )
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            railItems.forEach { (key, label, count) ->
                                SelectChip(
                                    text = if (count > 0) "$label $count" else label,
                                    selected = category == key,
                                    onClick = { category = key }
                                )
                            }
                        }
                        VSpace(8.dp)
                        TemplateFiltersAndGrid(
                            query = query, onQueryChange = { query = it },
                            variantFilter = variantFilter, onVariantChange = { variantFilter = it },
                            filtered = filtered, state = state, onPick = onPick,
                            onReset = resetFilters
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateFiltersAndGrid(
    query: String,
    onQueryChange: (String) -> Unit,
    variantFilter: String,
    onVariantChange: (String) -> Unit,
    filtered: List<TemplateInfo>,
    state: com.hellomind.app.state.EditorState,
    onPick: (TemplateInfo) -> Unit,
    onReset: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = L("搜索模板名称、场景或结构…"),
            modifier = Modifier.weight(1f),
            singleLine = true
        )
    }
    VSpace(8.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("全部", "示例模板", "空白模板").forEach { key ->
            SelectChip(
                text = if (key == "全部") L("全部") else L(key),
                selected = variantFilter == key,
                onClick = { onVariantChange(key) }
            )
        }
    }
    VSpace(10.dp)
    if (filtered.isEmpty()) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(L("没有找到匹配的模板"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            VSpace(6.dp)
            Text(L("试试其他关键词，或清空筛选条件"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(10.dp)
            ToolButton(L("清空筛选"), onClick = onReset)
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(205.dp),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            items(filtered, key = { it.id }) { t ->
                TemplateCard(
                    template = t,
                    modifier = Modifier.fillMaxWidth(),
                    favorite = t.id in state.favoriteTemplates,
                    onToggleFavorite = { state.toggleTemplateFavorite(t.id) },
                    onApply = { onPick(t) }
                )
            }
        }
    }
}

@Composable
fun AboutDialog(state: com.hellomind.app.state.EditorState) {
    if (!state.showAbout) return
    Dialog(onDismissRequest = { state.showAbout = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.92f).widthIn(max = 460.dp).clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LogoMark(size = 72.dp)
            VSpace(12.dp)
            Wordmark(size = 26.sp)
            Text(L("v0.1.5 · Apache-2.0 开源许可"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            VSpace(14.dp)
            Text(
                L("一款免费、完全离线、注重设计感的开源思维导图。\n支持 8 种结构、{1} 套主题、{0} 套模板，并可与 XMind、Markdown、OPML、FreeMind 文件互通。", Templates.all.size, Themes.all.size),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp
            )
            VSpace(12.dp)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                AboutValueRow(
                    label = L("GitHub 仓库"),
                    value = APP_REPO_URL,
                    url = APP_REPO_URL,
                    primaryLabel = L("打开"),
                    state = state
                )
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
                AboutValueRow(
                    label = L("联系邮箱"),
                    value = APP_CONTACT_EMAIL,
                    url = "mailto:$APP_CONTACT_EMAIL",
                    primaryLabel = L("复制"),
                    state = state
                )
            }
            VSpace(12.dp)
            listOf(
                "Kotlin Multiplatform + Compose Multiplatform",
                L("Windows 桌面与 Android 同源"),
                L("无账号、无广告、无网络请求")
            ).forEach { line ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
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
                Text(L("好的，继续创作"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AboutValueRow(
    label: String,
    value: String,
    url: String,
    primaryLabel: String,
    state: com.hellomind.app.state.EditorState
) {
    val clipboard = LocalClipboardManager.current
    fun copyValue() {
        clipboard.setText(AnnotatedString(value))
        state.toast(L("已复制：{0}", value))
    }
    fun openValue() {
        if (!openUrl(url)) {
            copyValue()
            state.toast(if (url.startsWith("mailto:")) L("未能打开邮件程序，已复制：{0}", value) else L("未能打开浏览器，已复制：{0}", value))
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
            clipboard.setText(AnnotatedString(value))
            openValue()
        }.padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value, fontSize = 13.sp, color = Brand.Indigo, fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        ToolButton(primaryLabel, onClick = {
            if (primaryLabel == L("复制")) copyValue() else openValue()
        })
    }
}

@Composable
fun LanguageDialog(state: com.hellomind.app.state.EditorState) {
    if (!state.showLanguage) return
    Dialog(
        onDismissRequest = { state.showLanguage = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth(0.9f).widthIn(max = 520.dp).clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L("切换语言"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(L("选择界面显示语言，立即生效并记住你的选择"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToolButton(L("关闭"), onClick = { state.showLanguage = false })
            }
            VSpace(16.dp)
            AppLanguage.entries.toList().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { lang ->
                        val selected = state.language == lang
                        val shape = RoundedCornerShape(12.dp)
                        Row(
                            Modifier.weight(1f).clip(shape)
                                .background(if (selected) Brand.Indigo.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .border(if (selected) 1.5.dp else 1.dp, if (selected) Brand.Indigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), shape)
                                .clickable { state.changeLanguage(lang) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Dot(if (selected) Brand.Indigo else Brand.Muted.copy(alpha = 0.5f), 7.dp)
                            HSpace(8.dp)
                            Text(
                                lang.nativeName,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Brand.Indigo else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Indigo)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                VSpace(10.dp)
            }
            VSpace(6.dp)
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Indigo)
                    .clickable { state.showLanguage = false }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(L("完成"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun RenameDialog(state: com.hellomind.app.state.EditorState, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(state.sheet.title) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L("重命名导图"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            SoftTextField(
                value = draft, onValueChange = { draft = it }, placeholder = L("导图名称"),
                modifier = Modifier.fillMaxWidth(),
                requestFocusOnAppear = true,
                selectAllOnFocus = true,
                onEnter = {
                    state.setSheetTitle(draft)
                    onDismiss()
                }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                state.setSheetTitle(draft)
                onDismiss()
            }) { Text(L("确定")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("取消")) } }
    )
}

@Composable
fun UnsavedChangesDialog(controller: AppController) {
    if (!controller.showUnsaved) return
    val title = controller.state.sheet.title.ifBlank { L("未命名导图") }
    val confirmFocus = remember { FocusRequester() }
    // Default focus on L("保存"): Enter confirms, Esc cancels (onDismissRequest).
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { confirmFocus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = { controller.cancelUnsaved() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(L("有未保存的修改"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                L("当前导图「{0}」还有未保存的修改，要先保存吗？", title),
                fontSize = 13.sp, lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = { controller.saveUnsavedAndContinue() },
                modifier = Modifier
                    .focusRequester(confirmFocus)
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) {
                            controller.saveUnsavedAndContinue(); true
                        } else false
                    }
            ) { Text(L("保存")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { controller.discardUnsavedAndContinue() }) { Text(L("不保存")) }
                TextButton(onClick = { controller.cancelUnsaved() }) { Text(L("取消")) }
            }
        }
    )
}

@Composable
fun RecoveryDialog(controller: AppController) {
    val doc = controller.pendingRecovery ?: return
    val title = doc.sheets.firstOrNull()?.title?.ifBlank { L("未命名导图") } ?: L("未命名导图")
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { confirmFocus.requestFocus() }
    }
    AlertDialog(
        // Esc / click-outside must never silently throw away a recovered document: only the two
        // explicit buttons decide its fate.
        onDismissRequest = { },
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = false),
        title = { Text(L("恢复未保存的编辑？"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                L("检测到上次退出前还有未保存的内容「{0}」。是否恢复到编辑器继续编辑？", title),
                fontSize = 13.sp, lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(
                onClick = { controller.acceptRecovery() },
                modifier = Modifier
                    .focusRequester(confirmFocus)
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) {
                            controller.acceptRecovery(); true
                        } else false
                    }
            ) { Text(L("恢复")) }
        },
        dismissButton = { TextButton(onClick = { controller.discardRecovery() }) { Text(L("丢弃")) } }
    )
}

private data class ShortcutEntry(val keys: String, val desc: String)
private data class ShortcutGroup(val title: String, val entries: List<ShortcutEntry>)

private fun shortcutGroups(): List<ShortcutGroup> = listOf(
    ShortcutGroup(
        L("编辑"),
        listOf(
            ShortcutEntry("Tab", L("添加子主题")),
            ShortcutEntry("Enter", L("添加同级主题")),
            ShortcutEntry(L("F2 / 双击"), L("编辑文字")),
            ShortcutEntry("Delete", L("删除所选主题")),
            ShortcutEntry("Ctrl + Z", L("撤销")),
            ShortcutEntry("Ctrl + Y", L("重做")),
            ShortcutEntry("Ctrl + S", L("保存 .hmm")),
            ShortcutEntry("Ctrl + O", L("打开文件")),
            ShortcutEntry("Ctrl + N", L("新建空白导图")),
            ShortcutEntry("Ctrl + Shift + E", L("重复上次导出"))
        )
    ),
    ShortcutGroup(
        L("导航与视图"),
        listOf(
            ShortcutEntry("F", L("居中并放大所选主题")),
            ShortcutEntry("Ctrl + F", L("搜索主题")),
            ShortcutEntry("F3", L("下一处匹配")),
            ShortcutEntry("Ctrl + =", L("放大")),
            ShortcutEntry("Ctrl + -", L("缩小")),
            ShortcutEntry("Ctrl + 0", L("恢复 100%")),
            ShortcutEntry("Ctrl + 1", L("适应画布")),
            ShortcutEntry("Ctrl + 2", L("适应选中分支")),
            ShortcutEntry("F9", L("专注模式（隐藏面板）")),
            ShortcutEntry("Alt + 1", L("展开 / 收起大纲")),
            ShortcutEntry("Alt + 2", L("展开 / 收起属性")),
            ShortcutEntry("Ctrl + Shift + D", L("切换浅色 / 深色界面")),
            ShortcutEntry("? / F1", L("打开本快捷键面板")),
            ShortcutEntry("Esc", L("取消 / 返回 / 关闭"))
        )
    ),
    ShortcutGroup(
        L("鼠标与触控板"),
        listOf(
            ShortcutEntry(L("滚轮"), L("以指针为中心缩放")),
            ShortcutEntry(L("Shift + 滚轮"), L("横向平移画布")),
            ShortcutEntry(L("中键拖拽"), L("平移画布")),
            ShortcutEntry(L("左键空白拖拽"), L("平移画布")),
            ShortcutEntry(L("右键空白拖拽"), L("框选区域缩放")),
            ShortcutEntry(L("鼠标侧键"), L("视图后退 / 前进")),
            ShortcutEntry("Alt + ← / →", L("视图后退 / 前进")),
            ShortcutEntry(L("双指滑动"), L("平移画布")),
            ShortcutEntry(L("双指捏合"), L("缩放画布")),
            ShortcutEntry(L("右键主题"), L("打开主题快捷菜单")),
            ShortcutEntry(L("双击空白"), L("取消选择"))
        )
    )
)

@Composable
fun ShortcutsDialog(state: com.hellomind.app.state.EditorState) {
    if (!state.showShortcuts) return
    Dialog(
        onDismissRequest = { state.showShortcuts = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier.fillMaxWidth(0.93f).widthIn(max = 760.dp).heightIn(max = 700.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(L("快捷键与操作"), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        HSpace(10.dp)
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Brand.Indigo.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(L("按 ? 或 F1 随时打开"), fontSize = 10.5.sp, color = Brand.Indigo, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(L("HelloMind 桌面端常用键盘、鼠标与触控板操作"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ToolButton(L("关闭"), onClick = { state.showShortcuts = false })
            }
            VSpace(14.dp)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                shortcutGroups().forEach { group ->
                    SectionLabel(group.title)
                    group.entries.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { entry ->
                                ShortcutRow(entry, Modifier.weight(1f))
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    VSpace(8.dp)
                }
                Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp).height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)))
                VSpace(10.dp)
                Text(
                    L("提示：小地图在画布右上角，点击或拖动即可快速跳转；缩放条上的百分比可展开 50%–200% 预设。"),
                    fontSize = 11.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ShortcutRow(entry: ShortcutEntry, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(entry.desc, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        HSpace(8.dp)
        Box(
            Modifier.clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f), RoundedCornerShape(7.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(entry.keys, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f))
        }
    }
}