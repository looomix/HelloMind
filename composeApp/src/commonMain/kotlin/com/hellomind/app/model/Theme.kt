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

    // ---- 14 additional themes: 19 light + 5 dark = 24 total -------------------------------

    val galaxy = MindTheme(
        id = "galaxy", name = "星河", dark = true,
        bg = 0xFF0D1024, bgDot = 0xFF23284A, chrome = 0xFF171B35, chromeBorder = 0xFF2E3560,
        textPrimary = 0xFFECEEFF, textSecondary = 0xFF9CA4D0,
        rootFillA = 0xFF6366F1, rootFillB = 0xFFA855F7, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF818CF8, 0xFFC084FC, 0xFF38BDF8, 0xFFF472B6, 0xFF34D399, 0xFFFBBF24, 0xFFA78BFA, 0xFF22D3EE),
        level1Text = 0xFF0D1024, nodeFill = 0xFF1D2342, nodeText = 0xFFECEEFF, nodeSubText = 0xFF9CA4D0,
        selection = 0xFF818CF8, selectionSoft = 0x40818CF8
    )

    val mint = MindTheme(
        id = "mint", name = "薄荷", dark = false,
        bg = 0xFFF0FBF7, bgDot = 0xFFD2EFE4, chrome = 0xFFFFFFFF, chromeBorder = 0xFFD5EEE4,
        textPrimary = 0xFF0F3328, textSecondary = 0xFF5B8072,
        rootFillA = 0xFF10B981, rootFillB = 0xFF0D9488, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF10B981, 0xFF14B8A6, 0xFF06B6D4, 0xFF22C55E, 0xFF0EA5E9, 0xFF34D399, 0xFF84CC16, 0xFF2DD4BF),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF12352A, nodeSubText = 0xFF5D8274,
        selection = 0xFF10B981, selectionSoft = 0x3310B981
    )

    val mocha = MindTheme(
        id = "mocha", name = "摩卡", dark = false,
        bg = 0xFFF9F5F0, bgDot = 0xFFEADFD3, chrome = 0xFFFFFCF8, chromeBorder = 0xFFEADFD3,
        textPrimary = 0xFF3B2A20, textSecondary = 0xFF8A7365,
        rootFillA = 0xFF8B5E3C, rootFillB = 0xFF6F4E37, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF8B5E3C, 0xFFA16D45, 0xFF6F7D4E, 0xFFB4533C, 0xFF7A6A8A, 0xFFC08552, 0xFF5F6F65, 0xFF9A6B4F),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFBF6, nodeText = 0xFF3B2A20, nodeSubText = 0xFF866F61,
        selection = 0xFF8B5E3C, selectionSoft = 0x338B5E3C
    )

    val mist = MindTheme(
        id = "mist", name = "晨雾", dark = false,
        bg = 0xFFF4F6FA, bgDot = 0xFFDCE2EC, chrome = 0xFFFFFFFF, chromeBorder = 0xFFDDE3EE,
        textPrimary = 0xFF1F2937, textSecondary = 0xFF667085,
        rootFillA = 0xFF64748B, rootFillB = 0xFF475569, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF64748B, 0xFF475569, 0xFF3B82F6, 0xFF0EA5E9, 0xFF64748B, 0xFF8B5CF6, 0xFF14B8A6, 0xFF6B7280),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF1F2937, nodeSubText = 0xFF667085,
        selection = 0xFF64748B, selectionSoft = 0x3364748B
    )

    val lemon = MindTheme(
        id = "lemon", name = "柠檬", dark = false,
        bg = 0xFFFFFBEB, bgDot = 0xFFF5E7B8, chrome = 0xFFFFFEF7, chromeBorder = 0xFFF3E6BD,
        textPrimary = 0xFF3A2E0B, textSecondary = 0xFF8A7A3E,
        rootFillA = 0xFFEAB308, rootFillB = 0xFFF59E0B, rootText = 0xFF3A2E0B,
        branchColors = listOf(0xFFEAB308, 0xFFF59E0B, 0xFFD97706, 0xFF84CC16, 0xFFF97316, 0xFFCA8A04, 0xFF65A30D, 0xFFFB923C),
        level1Text = 0xFF3A2E0B, nodeFill = 0xFFFFFDF2, nodeText = 0xFF3A2E0B, nodeSubText = 0xFF8A7A3E,
        selection = 0xFFD97706, selectionSoft = 0x33D97706
    )

    val coral = MindTheme(
        id = "coral", name = "珊瑚", dark = false,
        bg = 0xFFFFF5F3, bgDot = 0xFFFADCD6, chrome = 0xFFFFFFFF, chromeBorder = 0xFFF9DDD7,
        textPrimary = 0xFF3D1C17, textSecondary = 0xFF8E625B,
        rootFillA = 0xFFFF6F61, rootFillB = 0xFFFF8A65, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFFF6F61, 0xFFFF8A65, 0xFFF472B6, 0xFFEF4444, 0xFFFB923C, 0xFFE85D75, 0xFFF59E0B, 0xFFEC4899),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF3D1C17, nodeSubText = 0xFF8E625B,
        selection = 0xFFFF6F61, selectionSoft = 0x33FF6F61
    )

    val abyss = MindTheme(
        id = "abyss", name = "深海", dark = true,
        bg = 0xFF071A24, bgDot = 0xFF12394A, chrome = 0xFF0C2532, chromeBorder = 0xFF1A4354,
        textPrimary = 0xFFE6F7FA, textSecondary = 0xFF8FB6C0,
        rootFillA = 0xFF0891B2, rootFillB = 0xFF0F766E, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF22D3EE, 0xFF2DD4BF, 0xFF38BDF8, 0xFF34D399, 0xFF60A5FA, 0xFF14B8A6, 0xFF818CF8, 0xFF06B6D4),
        level1Text = 0xFF071A24, nodeFill = 0xFF10303F, nodeText = 0xFFE6F7FA, nodeSubText = 0xFF9FC2CB,
        selection = 0xFF22D3EE, selectionSoft = 0x4022D3EE
    )

    val moss = MindTheme(
        id = "moss", name = "苔藓", dark = false,
        bg = 0xFFF6F7F0, bgDot = 0xFFE3E8D2, chrome = 0xFFFCFDF8, chromeBorder = 0xFFE2E8D2,
        textPrimary = 0xFF26301A, textSecondary = 0xFF6B7759,
        rootFillA = 0xFF6B8E23, rootFillB = 0xFF4D7C0F, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF6B8E23, 0xFF4D7C0F, 0xFF3F6212, 0xFF65A30D, 0xFF84A98C, 0xFF52796F, 0xFFA3B18A, 0xFF7F8C5A),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFCFDF6, nodeText = 0xFF26301A, nodeSubText = 0xFF6B7759,
        selection = 0xFF6B8E23, selectionSoft = 0x336B8E23
    )

    val library = MindTheme(
        id = "library", name = "书卷", dark = false,
        bg = 0xFFF7F3E9, bgDot = 0xFFE8DFC9, chrome = 0xFFFFFDF7, chromeBorder = 0xFFE8DFC9,
        textPrimary = 0xFF2B2A26, textSecondary = 0xFF756F60,
        rootFillA = 0xFF1E3A5F, rootFillB = 0xFF2C5282, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF1E3A5F, 0xFF2F5D50, 0xFF7B3F3F, 0xFF8B6914, 0xFF3C4A5C, 0xFF5B4B8A, 0xFF4A6B6B, 0xFF6B4F3A),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFDF8, nodeText = 0xFF2B2A26, nodeSubText = 0xFF756F60,
        selection = 0xFF1E3A5F, selectionSoft = 0x331E3A5F
    )

    val retro = MindTheme(
        id = "retro", name = "复古", dark = false,
        bg = 0xFFF6EFE4, bgDot = 0xFFE6D7C2, chrome = 0xFFFFFBF3, chromeBorder = 0xFFE7D8C3,
        textPrimary = 0xFF3A2F26, textSecondary = 0xFF84705D,
        rootFillA = 0xFFB45309, rootFillB = 0xFF92400E, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFB45309, 0xFF0F766E, 0xFFCA8A04, 0xFF7C2D12, 0xFF4D6A57, 0xFF8B5E83, 0xFFA16207, 0xFF9A3412),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFF9EE, nodeText = 0xFF3A2F26, nodeSubText = 0xFF84705D,
        selection = 0xFFB45309, selectionSoft = 0x33B45309
    )

    val violet = MindTheme(
        id = "violet", name = "紫罗兰", dark = false,
        bg = 0xFFF8F4FF, bgDot = 0xFFE7DDFA, chrome = 0xFFFFFFFF, chromeBorder = 0xFFE8DFFA,
        textPrimary = 0xFF2A1B45, textSecondary = 0xFF726293,
        rootFillA = 0xFF7C3AED, rootFillB = 0xFFC026D3, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF7C3AED, 0xFF9333EA, 0xFFC026D3, 0xFF6366F1, 0xFFA855F7, 0xFFD946EF, 0xFF4F46E5, 0xFF8B5CF6),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF2A1B45, nodeSubText = 0xFF726293,
        selection = 0xFF7C3AED, selectionSoft = 0x337C3AED
    )

    val solstice = MindTheme(
        id = "solstice", name = "极昼", dark = false,
        bg = 0xFFF3FAFF, bgDot = 0xFFD8ECFA, chrome = 0xFFFFFFFF, chromeBorder = 0xFFD9ECFA,
        textPrimary = 0xFF102A43, textSecondary = 0xFF5C7C99,
        rootFillA = 0xFF0284C7, rootFillB = 0xFF38BDF8, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFF0284C7, 0xFF38BDF8, 0xFF0EA5E9, 0xFF2563EB, 0xFF06B6D4, 0xFF60A5FA, 0xFF14B8A6, 0xFF3B82F6),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF102A43, nodeSubText = 0xFF5C7C99,
        selection = 0xFF0284C7, selectionSoft = 0x330284C7
    )

    val graphite = MindTheme(
        id = "graphite", name = "石墨", dark = true,
        bg = 0xFF111214, bgDot = 0xFF26282D, chrome = 0xFF1A1C20, chromeBorder = 0xFF30343B,
        textPrimary = 0xFFF2F4F7, textSecondary = 0xFFA8B0BD,
        rootFillA = 0xFF52525B, rootFillB = 0xFF3F3F46, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFA1A1AA, 0xFF93C5FD, 0xFF6EE7B7, 0xFFFCD34D, 0xFFF9A8D4, 0xFFC4B5FD, 0xFF5EEAD4, 0xFFFDBA74),
        level1Text = 0xFF111214, nodeFill = 0xFF22252B, nodeText = 0xFFF2F4F7, nodeSubText = 0xFFA8B0BD,
        selection = 0xFFA1A1AA, selectionSoft = 0x40A1A1AA
    )

    val dawn = MindTheme(
        id = "dawn", name = "晨曦", dark = false,
        bg = 0xFFFFF8F4, bgDot = 0xFFFBE4D3, chrome = 0xFFFFFFFF, chromeBorder = 0xFFF9E5D6,
        textPrimary = 0xFF3B2318, textSecondary = 0xFF8C6A59,
        rootFillA = 0xFFF472B6, rootFillB = 0xFFFB923C, rootText = 0xFFFFFFFF,
        branchColors = listOf(0xFFF472B6, 0xFFFB923C, 0xFFF43F5E, 0xFFF59E0B, 0xFFEC4899, 0xFFFDBA74, 0xFFE879F9, 0xFFF97316),
        level1Text = 0xFFFFFFFF, nodeFill = 0xFFFFFFFF, nodeText = 0xFF3B2318, nodeSubText = 0xFF8C6A59,
        selection = 0xFFF472B6, selectionSoft = 0x33F472B6
    )

    val all: List<MindTheme> = listOf(
        aurora, ocean, forest, sunset, sakura, candy, paper, mono, midnight, neon,
        galaxy, mint, mocha, mist, lemon, coral, abyss, moss, library, retro, violet, solstice, graphite, dawn
    )

    fun byId(id: String): MindTheme = all.firstOrNull { it.id == id } ?: aurora
}

/** A one-tap topic style preset shown in the inspector. */
data class QuickStylePreset(
    val id: String,
    val nameKey: String,
    val fill: (MindTheme, Int) -> Long,
    val text: (MindTheme, Int) -> Long,
    val bold: Boolean
)

object QuickStyles {
    private fun mix(a: Long, b: Long, t: Float): Long {
        val r = (((a shr 16) and 0xFF) * (1 - t) + ((b shr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
        val g = (((a shr 8) and 0xFF) * (1 - t) + ((b shr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
        val bl = ((a and 0xFF) * (1 - t) + (b and 0xFF) * t).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
    }

    val all: List<QuickStylePreset> = listOf(
        QuickStylePreset(
            "accent", "主题强调",
            fill = { theme, depth -> theme.branchColor(if (depth <= 0) -1 else depth - 1) },
            text = { _, _ -> 0xFFFFFFFF },
            bold = true
        ),
        QuickStylePreset(
            "soft", "柔和底色",
            fill = { theme, depth -> mix(theme.branchColor(if (depth <= 0) -1 else depth - 1), 0xFFFFFFFF, 0.82f) },
            text = { theme, _ -> theme.textPrimary },
            bold = false
        ),
        QuickStylePreset(
            "warm", "暖色卡片",
            fill = { _, _ -> 0xFFFFE8D6 },
            text = { _, _ -> 0xFF8A3B12 },
            bold = false
        ),
        QuickStylePreset(
            "cool", "冷色卡片",
            fill = { _, _ -> 0xFFDCEEFF },
            text = { _, _ -> 0xFF0C4A6E },
            bold = false
        ),
        QuickStylePreset(
            "plain", "极简留白",
            fill = { theme, _ -> theme.nodeFill },
            text = { theme, _ -> theme.nodeText },
            bold = false
        ),
        QuickStylePreset(
            "alert", "重点警示",
            fill = { _, _ -> 0xFFFFE4E6 },
            text = { _, _ -> 0xFF9F1239 },
            bold = true
        )
    )

    fun byId(id: String): QuickStylePreset? = all.firstOrNull { it.id == id }
}
