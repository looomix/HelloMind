package com.hellomind.app.platform

import com.hellomind.app.i18n.L

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hellomind.app.state.UiPrefsCodec
import com.hellomind.app.ui.Brand
import com.hellomind.app.ui.HSpace
import com.hellomind.app.ui.HoverTip
import com.hellomind.app.ui.SoftTextField
import com.hellomind.app.ui.ToolButton
import com.hellomind.app.ui.VSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal enum class PickerMode { OPEN, SAVE }

internal class PickerRequest(
    val mode: PickerMode,
    val title: String,
    val subtitle: String,
    val extensions: List<String>,
    val suggestedName: String,
    val confirmLabel: String,
    val onConfirm: (File) -> Unit,
    val onCancel: () -> Unit
)

internal class DesktopFileGate(
    private val scope: CoroutineScope,
    var startDir: File
) : FileGate {
    var pending by mutableStateOf<PickerRequest?>(null)
        private set

    fun cancel() {
        val request = pending
        pending = null
        request?.onCancel?.invoke()
    }

    fun complete(file: File) {
        val request = pending
        pending = null
        val canonical = runCatching { file.canonicalFile }.getOrElse { file }
        canonical.parentFile?.takeIf { it.isDirectory }?.let { startDir = it }
        request?.onConfirm?.invoke(canonical)
    }

    override fun openFile(
        extensions: List<String>,
        onResult: (name: String, bytes: ByteArray, path: String?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (pending != null) {
            onError(L("请先完成当前的文件操作"))
            return
        }
        val supported = extensions.filter { it.isNotBlank() && it != "*" }
        pending = PickerRequest(
            mode = PickerMode.OPEN,
            title = L("打开文件"),
            subtitle = if (supported.isEmpty()) L("选择要打开的文件") else L("支持 ") + supported.joinToString(" / ") { ".$it" },
            extensions = extensions,
            suggestedName = "",
            confirmLabel = L("打开"),
            onConfirm = { file ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) { runCatching { Triple(file.name, file.readBytes(), file.absolutePath) } }
                    result.onSuccess { (name, bytes, path) -> onResult(name, bytes, path) }
                        .onFailure { t -> onError(L("无法读取文件：{0}", t.message ?: L("未知错误"))) }
                }
            },
            onCancel = {}
        )
    }

    override fun saveFile(
        suggestedName: String,
        bytes: ByteArray,
        onDone: (Boolean, String?) -> Unit,
        onError: (String) -> Unit
    ) {
        if (pending != null) {
            onError(L("请先完成当前的文件操作"))
            return
        }
        val ext = suggestedName.substringAfterLast('.', "")
        pending = PickerRequest(
            mode = PickerMode.SAVE,
            title = L("保存文件"),
            subtitle = L("选择保存位置和文件名"),
            extensions = if (ext.isEmpty()) listOf("*") else listOf(ext),
            suggestedName = suggestedName,
            confirmLabel = L("保存"),
            onConfirm = { file ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            file.parentFile?.mkdirs()
                            // Write next to the target first, then move atomically, so a crash or
                            // full disk mid-write never leaves the existing document truncated.
                            val tmp = File(file.parentFile ?: startDir, file.name + ".part")
                            tmp.writeBytes(bytes)
                            runCatching { Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                                .onFailure {
                                    runCatching { tmp.copyTo(file, overwrite = true) }
                                    runCatching { tmp.delete() }
                                }
                            file.absolutePath
                        }
                    }
                    result.onSuccess { path -> onDone(true, path) }
                        .onFailure { t -> onError(L("保存失败：{0}", t.message ?: L("无法写入文件"))) }
                }
            },
            onCancel = { onDone(false, null) }
        )
    }

    override fun exportFile(
        suggestedName: String,
        mime: String,
        bytes: ByteArray,
        onDone: (Boolean, String?) -> Unit,
        onError: (String) -> Unit
    ) {
        saveFile(suggestedName, bytes, onDone, onError)
    }
}

@Composable
actual fun rememberFileGate(): FileGate {
    val scope = rememberCoroutineScope()
    return remember(scope) {
        val home = File(System.getProperty("user.home") ?: ".")
        val remembered = runCatching {
            AppStorage.readPrefs()?.let { UiPrefsCodec.decode(it)?.lastDir }
        }.getOrNull()
        val start = remembered?.let { File(it) }?.takeIf { it.isDirectory }
            ?: File(home, "Documents").takeIf { it.isDirectory }
            ?: home
        DesktopFileGate(scope, start)
    }
}

@Composable
actual fun FileGateHost(gate: FileGate) {
    val desktopGate = gate as? DesktopFileGate ?: return
    val request = desktopGate.pending ?: return
    DesktopFilePickerDialog(desktopGate, request)
}

private class QuickPlace(val label: String, val badge: String, val color: Color, val dir: File)

@Composable
private fun DesktopFilePickerDialog(gate: DesktopFileGate, request: PickerRequest) {
    var currentDir by remember(request) { mutableStateOf(gate.startDir) }
    var pathText by remember(request) { mutableStateOf(gate.startDir.absolutePath) }
    var selected by remember(request) { mutableStateOf<File?>(null) }
    var fileName by remember(request) { mutableStateOf(request.suggestedName) }
    var error by remember(request) { mutableStateOf<String?>(null) }
    var newFolderOpen by remember(request) { mutableStateOf(false) }
    var newFolderName by remember(request) { mutableStateOf("") }
    var overwriteFor by remember(request) { mutableStateOf<File?>(null) }
    var refreshTick by remember(request) { mutableStateOf(0) }
    var dismissArmed by remember(request) { mutableStateOf(false) }

    // The click that opens the dialog can deliver its release to the newly created dialog
    // window (outside the card), which would otherwise dismiss it in the same instant.
    LaunchedEffect(request) {
        delay(280)
        dismissArmed = true
    }

    LaunchedEffect(currentDir, refreshTick) {
        if (pathText != currentDir.absolutePath) pathText = currentDir.absolutePath
    }

    val quickPlaces = remember(request) {
        val home = File(System.getProperty("user.home") ?: ".")
        val list = ArrayList<QuickPlace>()
        list += QuickPlace(L("主文件夹"), "⌂", Brand.Indigo, home)
        listOf(
            Triple(L("桌面"), "▭", File(home, "Desktop")),
            Triple(L("文档"), "▤", File(home, "Documents")),
            Triple(L("下载"), "↓", File(home, "Downloads"))
        ).forEach { (label, badge, dir) ->
            if (dir.isDirectory) list += QuickPlace(label, badge, Brand.Violet, dir)
        }
        File.listRoots()?.forEach { root ->
            list += QuickPlace(root.path, root.path.take(2), Brand.Teal, root)
        }
        list.distinctBy { it.dir.absolutePath }
    }

    val entries = remember(currentDir, refreshTick, request.extensions, request.mode) {
        listEntries(currentDir, request.extensions, request.mode)
    }

    fun go(dir: File) {
        val target = runCatching { dir.canonicalFile }.getOrElse { dir }
        if (!target.isDirectory || !target.canRead()) {
            error = L("无法打开该文件夹")
            return
        }
        currentDir = target
        pathText = target.absolutePath
        selected = null
        error = null
        overwriteFor = null
        newFolderOpen = false
        newFolderName = ""
        refreshTick++
    }

    fun navigate() {
        val raw = pathText.trim().trim('"')
        if (raw.isEmpty()) return
        val target = File(raw).let { if (it.isAbsolute) it else File(currentDir, raw) }
        if (target.isDirectory) go(target) else error = L("找不到该文件夹")
    }

    fun createFolder() {
        val name = newFolderName.trim()
        if (name.isEmpty() || name.contains('/') || name.contains('\\')) {
            error = L("请输入有效的文件夹名称")
            return
        }
        val dir = File(currentDir, name)
        if (dir.exists()) {
            error = L("文件夹已存在")
            return
        }
        if (dir.mkdirs()) {
            newFolderOpen = false
            newFolderName = ""
            error = null
            selected = dir
            refreshTick++
        } else {
            error = L("无法创建文件夹")
        }
    }

    fun confirmNow() {
        error = null
        if (request.mode == PickerMode.OPEN) {
            val selectedFile = selected
            if (selectedFile != null && selectedFile.isDirectory) {
                go(selectedFile)
                return
            }
            val typed = fileName.trim()
            // A freshly typed name wins over the previously clicked item; otherwise fall back to the selection.
            val candidate = when {
                typed.isNotEmpty() -> if (File(typed).isAbsolute) File(typed) else File(currentDir, typed)
                selectedFile != null && selectedFile.isFile -> selectedFile
                else -> null
            }
            if (candidate != null && candidate.isFile) {
                gate.complete(candidate)
            } else {
                error = L("请选择一个文件")
            }
        } else {
            val typed = fileName.trim()
            if (typed.isEmpty()) {
                error = L("请输入文件名")
                return
            }
            var target = File(typed).let { if (it.isAbsolute) it else File(currentDir, typed) }
            if (target.isDirectory) {
                error = L("文件名不能是文件夹")
                return
            }
            val ext = request.suggestedName.substringAfterLast('.', "")
            if (ext.isNotEmpty() && !target.name.lowercase().endsWith("." + ext.lowercase())) {
                target = File(target.parentFile ?: currentDir, target.name + "." + ext)
            }
            if (target.exists()) overwriteFor = target else gate.complete(target)
        }
    }

    val panelInteraction = remember(request) { MutableInteractionSource() }

    Dialog(
        onDismissRequest = { if (dismissArmed) gate.cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 900.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                // Swallow taps on empty panel areas so they do not fall through to the
                // dialog scrim and dismiss the picker unexpectedly.
                .clickable(interactionSource = panelInteraction, indication = null, onClick = {})
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        request.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        request.subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ToolButton("✕", onClick = { gate.cancel() })
            }
            VSpace(12.dp)

            Row(Modifier.weight(1f)) {
                // Quick-access sidebar
                Column(
                    Modifier.width(172.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(8.dp)
                ) {
                    Text(
                        L("快速访问"),
                        modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 6.dp),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(quickPlaces, key = { it.dir.absolutePath + "|" + it.label }) { place ->
                            val active = runCatching { place.dir.canonicalFile }.getOrNull() == currentDir
                            val interaction = remember(place.dir) { MutableInteractionSource() }
                            val hovered by interaction.collectIsHoveredAsState()
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        when {
                                            active -> Brand.Indigo.copy(alpha = 0.14f)
                                            hovered -> MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                            else -> Color.Transparent
                                        }
                                    )
                                    .hoverable(interaction)
                                    .clickable(interactionSource = interaction, indication = null) { go(place.dir) }
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                                        .background(place.color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        place.badge,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = place.color,
                                        maxLines = 1
                                    )
                                }
                                HSpace(8.dp)
                                Text(
                                    place.label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) Brand.Indigo else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                HSpace(14.dp)

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HoverTip(L("返回上一级文件夹")) {
                            ToolButton(L("↑ 上一级"), enabled = currentDir.parentFile != null, onClick = {
                                currentDir.parentFile?.let { go(it) }
                            })
                        }
                        HSpace(4.dp)
                        SoftTextField(
                            value = pathText,
                            onValueChange = { pathText = it },
                            placeholder = L("输入文件夹路径"),
                            onEnter = { navigate() },
                            minHeight = 38.dp,
                            modifier = Modifier.weight(1f)
                        )
                        HSpace(4.dp)
                        ToolButton(L("新建文件夹"), onClick = {
                            newFolderOpen = !newFolderOpen
                            newFolderName = ""
                            error = null
                        }, active = newFolderOpen)
                    }

                    if (newFolderOpen) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SoftTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                placeholder = L("新文件夹名称"),
                                onEnter = { createFolder() },
                                onEscape = { newFolderOpen = false; newFolderName = "" },
                                minHeight = 36.dp,
                                requestFocusOnAppear = true,
                                modifier = Modifier.width(300.dp)
                            )
                            HSpace(6.dp)
                            ToolButton(L("创建"), onClick = { createFolder() }, accent = Brand.Indigo)
                            ToolButton(L("取消"), onClick = { newFolderOpen = false; newFolderName = "" })
                        }
                    }

                    VSpace(8.dp)
                    Column(
                        Modifier.fillMaxWidth().weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                L("名称"),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                L("修改时间"),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)))
                        if (entries.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    L("这个文件夹里没有符合条件的项目"),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize().padding(4.dp)) {
                                items(entries, key = { it.absolutePath }) { file ->
                                    FileRow(
                                        file = file,
                                        selected = selected?.absolutePath == file.absolutePath,
                                        onClick = {
                                            selected = file
                                            if (file.isFile) fileName = file.name
                                            error = null
                                            overwriteFor = null
                                        },
                                        onDoubleClick = {
                                            if (file.isDirectory) {
                                                go(file)
                                            } else {
                                                selected = file
                                                fileName = file.name
                                                confirmNow()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (error != null) {
                        Text(
                            error ?: "",
                            modifier = Modifier.padding(top = 6.dp),
                            fontSize = 11.5.sp,
                            color = Brand.Coral
                        )
                    }
                }
            }

            VSpace(12.dp)
            if (overwriteFor != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Brand.Coral.copy(alpha = 0.11f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        L("“{0}” 已存在，要覆盖它吗？", overwriteFor?.name ?: ""),
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ToolButton(L("取消"), onClick = { overwriteFor = null })
                    HSpace(4.dp)
                    ToolButton(L("覆盖保存"), onClick = {
                        val target = overwriteFor
                        overwriteFor = null
                        if (target != null) gate.complete(target)
                    }, accent = Brand.Coral)
                }
                VSpace(8.dp)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    L("文件名"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HSpace(8.dp)
                SoftTextField(
                    value = fileName,
                    onValueChange = { fileName = it; overwriteFor = null },
                    placeholder = if (request.mode == PickerMode.SAVE) L("输入文件名") else L("选择或输入文件名"),
                    onEnter = { confirmNow() },
                    onEscape = { gate.cancel() },
                    requestFocusOnAppear = request.mode == PickerMode.SAVE,
                    minHeight = 40.dp,
                    modifier = Modifier.weight(1f)
                )
                HSpace(8.dp)
                ToolButton(L("取消"), onClick = { gate.cancel() })
                HSpace(4.dp)
                Box(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(Brand.Indigo)
                        .clickable { confirmNow() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        request.confirmLabel,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    file: File,
    selected: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val interaction = remember(file.absolutePath) { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    selected -> Brand.Indigo.copy(alpha = 0.13f)
                    hovered -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onDoubleClick = onDoubleClick
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileBadge(file)
        HSpace(9.dp)
        Text(
            file.name,
            modifier = Modifier.weight(1f),
            fontSize = 12.5.sp,
            fontWeight = if (file.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        HSpace(8.dp)
        Text(
            formatModified(file),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun FileBadge(file: File) {
    if (file.isDirectory) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                .background(Brand.Indigo.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(14.dp)) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = Brand.Indigo,
                    topLeft = Offset(0f, h * 0.22f),
                    size = Size(w, h * 0.78f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
                )
                drawRoundRect(
                    color = Brand.Indigo,
                    topLeft = Offset(0f, h * 0.08f),
                    size = Size(w * 0.52f, h * 0.34f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
                )
            }
        }
    } else {
        val extName = file.extension.lowercase().ifEmpty { "?" }
        val ext = extName.uppercase().take(3)
        val color = when (extName) {
            "hmm" -> Brand.Indigo
            "xmind" -> Brand.Violet
            "png", "jpg", "jpeg", "svg" -> Brand.Teal
            "pdf" -> Brand.Coral
            "md", "txt", "opml", "mm" -> Brand.Amber
            else -> Brand.Muted
        }
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(ext, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        }
    }
}

private fun listEntries(dir: File, extensions: List<String>, mode: PickerMode): List<File> {
    val all = runCatching { dir.listFiles() }.getOrNull() ?: return emptyList()
    val showAll = extensions.isEmpty() || extensions.contains("*")
    return all.filter { file ->
        if (file.isDirectory) return@filter true
        if (mode == PickerMode.OPEN && !showAll) {
            val lower = file.name.lowercase()
            extensions.any { lower.endsWith("." + it.lowercase()) }
        } else {
            true
        }
    }.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
}

private fun formatModified(file: File): String = runCatching {
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(file.lastModified()))
    if (file.isDirectory) L("文件夹") else stamp
}.getOrDefault("")