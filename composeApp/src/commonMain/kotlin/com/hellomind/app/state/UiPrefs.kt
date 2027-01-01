package com.hellomind.app.state

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A file the user opened or saved recently; [path] is only present on desktop. */
@Serializable
data class RecentFile(
    val name: String,
    val path: String,
    val title: String = "",
    val openedAt: Long = 0L
)

/**
 * Small UI preferences persisted between launches (side-panel state, panel widths, last export
 * format, recent files and color-scheme override). Everything is optional so an older or partial
 * prefs.json never breaks startup.
 */
@Serializable
data class UiPrefs(
    val showOutline: Boolean? = null,
    val showInspector: Boolean? = null,
    val outlineWidthDp: Float? = null,
    val inspectorWidthDp: Float? = null,
    val lastExportExt: String? = null,
    val chromeTheme: String? = null,
    val language: String? = null,
    val lastDir: String? = null,
    val recentFiles: List<RecentFile>? = null,
    val recentTemplates: List<String>? = null,
    val favoriteTemplates: List<String>? = null
)

object UiPrefsCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(p: UiPrefs): String = json.encodeToString(UiPrefs.serializer(), sanitize(p))

    fun decode(text: String): UiPrefs? = runCatching {
        sanitize(json.decodeFromString(UiPrefs.serializer(), text))
    }.getOrNull()

    /** Never let NaN, infinity or an out-of-range old version value collapse a side panel. */
    fun sanitize(p: UiPrefs): UiPrefs = p.copy(
        outlineWidthDp = p.outlineWidthDp?.takeIf { it.isFinite() }
            ?.coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP),
        inspectorWidthDp = p.inspectorWidthDp?.takeIf { it.isFinite() }
            ?.coerceIn(EditorState.MIN_PANEL_DP, EditorState.MAX_PANEL_DP),
        lastExportExt = p.lastExportExt?.trim()?.lowercase()?.takeIf { it.length <= 12 },
        chromeTheme = p.chromeTheme?.trim()?.lowercase()
            ?.takeIf { it == "auto" || it == "light" || it == "dark" },
        language = p.language?.trim()?.lowercase()?.takeIf { id ->
            id in setOf("zh-cn", "zh-tw", "en", "ko", "ja", "ru", "de", "fr", "es", "ar")
        },
        lastDir = p.lastDir?.trim()?.takeIf { it.isNotEmpty() && it.length <= 1024 },
        recentFiles = p.recentFiles?.let { list ->
            list.asSequence()
                .filter { it.path.isNotBlank() && it.path.length <= 1024 && it.name.isNotBlank() && it.name.length <= 260 }
                .distinctBy { it.path }
                .take(MAX_RECENT)
                .map { it.copy(title = it.title.take(260), openedAt = it.openedAt.coerceAtLeast(0L)) }
                .toList()
        },
        recentTemplates = sanitizeTemplateIds(p.recentTemplates, MAX_RECENT_TEMPLATES),
        favoriteTemplates = sanitizeTemplateIds(p.favoriteTemplates, MAX_FAVORITE_TEMPLATES)
    )

    private fun sanitizeTemplateIds(ids: List<String>?, limit: Int): List<String>? = ids?.asSequence()
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() && it.length <= 80 }
        ?.distinct()
        ?.take(limit)
        ?.toList()

    const val MAX_RECENT = 8
    const val MAX_RECENT_TEMPLATES = 8
    const val MAX_FAVORITE_TEMPLATES = 200
}