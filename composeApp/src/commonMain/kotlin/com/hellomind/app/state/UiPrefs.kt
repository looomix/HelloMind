package com.hellomind.app.state

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Small UI preferences persisted between launches (side-panel state, panel widths, last export
 * format). Everything is optional so an older or partial prefs.json never breaks startup.
 */
@Serializable
data class UiPrefs(
    val showOutline: Boolean? = null,
    val showInspector: Boolean? = null,
    val outlineWidthDp: Float? = null,
    val inspectorWidthDp: Float? = null,
    val lastExportExt: String? = null
)

object UiPrefsCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(p: UiPrefs): String = json.encodeToString(UiPrefs.serializer(), p)

    fun decode(text: String): UiPrefs? = runCatching { json.decodeFromString(UiPrefs.serializer(), text) }.getOrNull()
}
