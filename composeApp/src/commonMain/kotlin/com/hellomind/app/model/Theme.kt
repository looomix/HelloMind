package com.hellomind.app.model

import androidx.compose.ui.graphics.Color

data class MindTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val bg: Long,
    val bgDot: Long,
    val chrome: Long,
    val chromeBorder: Long,
    val textPrimary: Long,
    val textSecondary: Long,
    val rootFillA: Long,
    val rootFillB: Long,
    val rootText: Long,
    val branchColors: List<Long>,
    val level1Text: Long,
    val nodeFill: Long,
    val nodeText: Long,
    val nodeSubText: Long,
    val selection: Long,
    val selectionSoft: Long
) {
    fun branchColor(branch: Int): Long {
        if (branch < 0) return rootFillA
        val i = ((branch % branchColors.size) + branchColors.size) % branchColors.size
        return branchColors[i]
    }
}

fun Long.toColor(): Color = Color(this)
fun Long.withAlpha(alpha: Float): Long {
    val a = (alpha.coerceIn(0f, 1f) * 255f).toInt().toLong()
    return (a shl 24) or (this and 0xFFFFFFL)
}

object Themes {
    val aurora = MindTheme(
        id = "aurora", name = "极光", dark = false,
        bg = 0xFFF6F5FC, bgDot = 0xFFE3DFF3, chrome = 0xFFFFFFFF, chromeBorder = 0xFFE7E3F5,
        textPrimary = 0xFF1E1B3A, textSecondary = 0xFF6B6887,
        rootFillA = 0xFF5B4BE8, rootFillB = 0xFF8B5CF6, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF5B4BE8, 0xFF7C5CF0, 0xFF2E9BE6, 0xFF14B8A6, 0xFFF59E0B, 0xFFF06595, 0xFF3B82F6, 0xFF8B5CF6),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF22264A, nodeSubText = 0xFF6E7391,
        selection = 0xFF5B4BE8, selectionSoft = 0x335B4BE8
    )

    val ocean = MindTheme(
        id = "ocean", name = "海洋", dark = false,
        bg = 0xFFF1F8FD, bgDot = 0xFFD3E6F5, chrome = 0xFFFFFFFF, chromeBorder = 0xFFDCEBF7,
        textPrimary = 0xFF0F2540, textSecondary = 0xFF5D7896,
        rootFillA = 0xFF0EA5E9, rootFillB = 0xFF2563EB, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF0EA5E9, 0xFF2563EB, 0xFF06B6D4, 0xFF14B8A6, 0xFF6366F1, 0xFF3B82F6, 0xFF0891B2, 0xFF0284C7),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF12283F, nodeSubText = 0xFF64809D,
        selection = 0xFF2563EB, selectionSoft = 0x332563EB
    )

    val forest = MindTheme(
        id = "forest", name = "森林", dark = false,
        bg = 0xFFF4FAF5, bgDot = 0xFFD8ECDD, chrome = 0xFFFFFFFF, chromeBorder = 0xFFDCEFE1,
        textPrimary = 0xFF12301F, textSecondary = 0xFF5C7A68,
        rootFillA = 0xFF16A34A, rootFillB = 0xFF0D9488, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF16A34A, 0xFF0D9488, 0xFF65A30D, 0xFF059669, 0xFF0EA5E9, 0xFF84CC16, 0xFF10B981, 0xFF22C55E),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF173A27, nodeSubText = 0xFF5F806C,
        selection = 0xFF16A34A, selectionSoft = 0x3316A34A
    )

    val sunset = MindTheme(
        id = "sunset", name = "落日", dark = false,
        bg = 0xFFFFF7F2, bgDot = 0xFFFBE2D1, chrome = 0xFFFFFFFF, chromeBorder = 0xFFFAE3D4,
        textPrimary = 0xFF3A1B10, textSecondary = 0xFF8A6455,
        rootFillA = 0xFFF97316, rootFillB = 0xFFEC4899, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFF97316, 0xFFEC4899, 0xFFF59E0B, 0xFFEF4444, 0xFFFB923C, 0xFFE11D48, 0xFFD946EF, 0xFFEA580C),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF3B2015, nodeSubText = 0xFF8E6C5E,
        selection = 0xFFF97316, selectionSoft = 0x33F97316
    )

    val sakura = MindTheme(
        id = "sakura", name = "樱语", dark = false,
        bg = 0xFFFDF4F8, bgDot = 0xFFF6DCE9, chrome = 0xFFFFFFFF, chromeBorder = 0xFFF7DFEA,
        textPrimary = 0xFF3A1430, textSecondary = 0xFF8B5D7C,
        rootFillA = 0xFFEC4899, rootFillB = 0xFFA855F7, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFEC4899, 0xFFF472B6, 0xFFA855F7, 0xFFC084FC, 0xFFFB7185, 0xFF8B5CF6, 0xFFF9A8D4, 0xFFDB2777),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF3C1834, nodeSubText = 0xFF94688A,
        selection = 0xFFEC4899, selectionSoft = 0x33EC4899
    )

    val candy = MindTheme(
        id = "candy", name = "糖果", dark = false,
        bg = 0xFFF6F3FF, bgDot = 0xFFE4DCFA, chrome = 0xFFFFFFFF, chromeBorder = 0xFFE6DFFA,
        textPrimary = 0xFF231A47, textSecondary = 0xFF6E62A0,
        rootFillA = 0xFF8B5CF6, rootFillB = 0xFFEC4899, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF8B5CF6, 0xFFEC4899, 0xFF06B6D4, 0xFFF59E0B, 0xFF10B981, 0xFFF43F5E, 0xFF6366F1, 0xFF14B8A6),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF281D52, nodeSubText = 0xFF776CA8,
        selection = 0xFF8B5CF6, selectionSoft = 0x338B5CF6
    )

    val paper = MindTheme(
        id = "paper", name = "纸墨", dark = false,
        bg = 0xFFF7F1E3, bgDot = 0xFFE7DDC6, chrome = 0xFFFFFCF4, chromeBorder = 0xFFE9DFC8,
        textPrimary = 0xFF2E2A24, textSecondary = 0xFF7A7060,
        rootFillA = 0xFF3D3A34, rootFillB = 0xFF59544A, rootText = 0xFFFBF7EC,
        branchColors = listOf(0xFF8A6E4B, 0xFF6B705C, 0xFFA44A3F, 0xFF3D5A80, 0xFFBC6C25, 0xFF588157, 0xFF7F5539, 0xFF4A4E69),
        level1Text = 0xFFFBF7EC, nodeFill = 0xFFFFFBF0, nodeText = 0xFF2E2A24, nodeSubText = 0xFF7C7261,
        selection = 0xFF8A6E4B, selectionSoft = 0x338A6E4B
    )

    val mono = MindTheme(
        id = "mono", name = "极简", dark = false,
        bg = 0xFFFAFAFB, bgDot = 0xFFE8E8EC, chrome = 0xFFFFFFFF, chromeBorder = 0xFFE6E6EA,
        textPrimary = 0xFF111827, textSecondary = 0xFF6B7280,
        rootFillA = 0xFF111827, rootFillB = 0xFF374151, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF111827, 0xFF374151, 0xFF4B5563, 0xFF6B7280, 0xFF1F2937, 0xFF52525B, 0xFF71717A, 0xFF3F3F46),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF111827, nodeSubText = 0xFF6B7280,
        selection = 0xFF111827, selectionSoft = 0x33111827
    )

    val midnight = MindTheme(
        id = "midnight", name = "午夜", dark = true,
        bg = 0xFF0E1120, bgDot = 0xFF1E2440, chrome = 0xFF171B2E, chromeBorder = 0xFF2A3152,
        textPrimary = 0xFFE8EAF6, textSecondary = 0xFF9AA3C7,
        rootFillA = 0xFF4F46E5, rootFillB = 0xFF7C3AED, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF818CF8, 0xFFA78BFA, 0xFF38BDF8, 0xFF34D399, 0xFFFBBF24, 0xFFF472B6, 0xFF60A5FA, 0xFFC084FC),
        level1Text = 0xFF0E1120, nodeFill = 0xFF1C2138, nodeText = 0xFFE8EAF6, nodeSubText = 0xFF9AA3C7,
        selection = 0xFF818CF8, selectionSoft = 0x40818CF8
    )

    val neon = MindTheme(
        id = "neon", name = "霓虹", dark = true,
        bg = 0xFF0B0B15, bgDot = 0xFF21213A, chrome = 0xFF151528, chromeBorder = 0xFF2C2C4C,
        textPrimary = 0xFFF1F5F9, textSecondary = 0xFF94A3B8,
        rootFillA = 0xFF06B6D4, rootFillB = 0xFF8B5CF6, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF22D3EE, 0xFFA78BFA, 0xFFF472B6, 0xFF34D399, 0xFFFDE047, 0xFFFB923C, 0xFF818CF8, 0xFF2DD4BF),
        level1Text = 0xFF0B0B15, nodeFill = 0xFF1B1B33, nodeText = 0xFFF1F5F9, nodeSubText = 0xFF9CA7C0,
        selection = 0xFF22D3EE, selectionSoft = 0x4022D3EE
    )

    val all: List<MindTheme> = listOf(aurora, ocean, forest, sunset, sakura, candy, paper, mono, midnight, neon)

    fun byId(id: String): MindTheme = all.firstOrNull { it.id == id } ?: aurora
}
