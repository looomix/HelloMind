package com.hellomind.app.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** UI languages supported by HelloMind. Order is also the order shown in the language picker. */
enum class AppLanguage(val id: String, val nativeName: String) {
    ZH_CN("zh-CN", "简体中文"),
    ZH_TW("zh-TW", "繁體中文"),
    EN("en", "English"),
    KO("ko", "한국어"),
    JA("ja", "日本語"),
    RU("ru", "Русский"),
    DE("de", "Deutsch"),
    FR("fr", "Français"),
    ES("es", "Español"),
    AR("ar", "العربية");

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ZH_CN
    }
}

/**
 * In-app string catalogue. Chinese source strings are the keys; every other language maps the
 * exact same key to its translation (proper nouns such as HelloMind and XMind stay untouched).
 * Reading [current] is backed by Compose state, so calling [L] inside composition automatically
 * recomposes the UI when the user switches language.
 */
object I18n {
    var current by mutableStateOf(AppLanguage.ZH_CN)

    fun t(key: String): String = when (current) {
        AppLanguage.ZH_CN -> key
        AppLanguage.ZH_TW -> ZhTwStrings.map[key] ?: key
        AppLanguage.EN -> EnStrings.map[key] ?: key
        AppLanguage.KO -> KoStrings.map[key] ?: key
        AppLanguage.JA -> JaStrings.map[key] ?: key
        AppLanguage.RU -> RuStrings.map[key] ?: key
        AppLanguage.DE -> DeStrings.map[key] ?: key
        AppLanguage.FR -> FrStrings.map[key] ?: key
        AppLanguage.ES -> EsStrings.map[key] ?: key
        AppLanguage.AR -> ArStrings.map[key] ?: key
    }

    fun format(key: String, vararg args: Any?): String {
        var out = t(key)
        if (args.isNotEmpty()) {
            args.forEachIndexed { i, arg ->
                val value = arg?.toString() ?: ""
                out = out.replace("{" + i + "}", value)
            }
        }
        return out
    }
}

/** Localize a Chinese source string. */
fun L(key: String): String = I18n.t(key)

/** Localize a formatted Chinese source string using {0}, {1}, … placeholders. */
fun L(key: String, vararg args: Any?): String = I18n.format(key, *args)