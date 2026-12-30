package com.hellomind.app.io

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.hellomind.app.layout.EdgeKind
import com.hellomind.app.layout.MapEdge
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapNode
import com.hellomind.app.layout.RectF
import com.hellomind.app.layout.textWidthOf
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.toHexColor
import com.hellomind.app.platform.encodeJpeg
import com.hellomind.app.platform.encodePng
import com.hellomind.app.platform.makeTextMeasurer
import com.hellomind.app.render.DrawOptions
import com.hellomind.app.render.Renderer
import com.hellomind.app.render.drawMindMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object Exporters {

    const val MAX_DIM = 16000
    const val MAX_PIXELS = 40_000_000.0

    /**
     * Pixel size for a bitmap export of [w]×[h] world units at [scale].
     * The scale is reduced uniformly (same factor on both axes) so the aspect ratio is never
     * distorted and the total pixel count stays within a safe memory budget.
     */
    fun renderScale(w: Float, h: Float, scale: Float): Float {
        val bw = w.coerceAtLeast(1f)
        val bh = h.coerceAtLeast(1f)
        var s = scale.coerceAtLeast(0.01f)
        if (bw * s > MAX_DIM || bh * s > MAX_DIM) {
            s = kotlin.math.min(MAX_DIM / bw, MAX_DIM / bh)
        }
        val pixels = bw.toDouble() * s * (bh.toDouble() * s)
        if (pixels > MAX_PIXELS) {
            s = (s * kotlin.math.sqrt(MAX_PIXELS / pixels)).toFloat()
        }
        return s.coerceAtLeast(0.01f)
    }

    fun renderPixelSize(w: Float, h: Float, scale: Float): Pair<Int, Int> {
        val s = renderScale(w, h, scale)
        val pw = (w.coerceAtLeast(1f) * s).toInt().coerceIn(1, MAX_DIM)
        val ph = (h.coerceAtLeast(1f) * s).toInt().coerceIn(1, MAX_DIM)
        return pw to ph
    }

    fun renderBitmap(
        layout: MapLayout,
        theme: MindTheme,
        structure: StructureType,
        scale: Float = 2f
    ): ImageBitmap {
        val b = layout.bounds
        val eff = renderScale(b.w, b.h, scale)
        val (w, h) = renderPixelSize(b.w, b.h, scale)
        val bitmap = ImageBitmap(w, h)
        val canvas = Canvas(bitmap)
        val measurer = makeTextMeasurer()
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            withTransform({
                translate(-b.x * eff, -b.y * eff)
                scale(eff, eff, pivot = Offset.Zero)
            }) {
                drawMindMap(
                    layout, theme, measurer,
                    DrawOptions(showBackground = true, structure = structure)
                )
            }
        }
        return bitmap
    }

    fun exportPng(layout: MapLayout, theme: MindTheme, structure: StructureType, scale: Float = 2f): ByteArray {
        val bmp = renderBitmap(layout, theme, structure, scale)
        return encodePng(bmp)
    }

    fun exportJpeg(layout: MapLayout, theme: MindTheme, structure: StructureType, scale: Float = 2f, quality: Int = 90): ByteArray {
        val bmp = renderBitmap(layout, theme, structure, scale)
        return encodeJpeg(bmp, quality)
    }

    fun exportPdf(layout: MapLayout, theme: MindTheme, structure: StructureType, scale: Float = 2f): ByteArray {
        val bmp = renderBitmap(layout, theme, structure, scale)
        val jpeg = encodeJpeg(bmp, 90)
        return buildImagePdf(jpeg, bmp.width, bmp.height)
    }

    // ------------------------------------------------------------------ SVG

    private fun esc(s: String): String = buildString {
        for (c in s) when {
            // XML 1.0 forbids most control characters; drop them so the SVG stays well-formed.
            c.code < 0x20 && c != '\t' && c != '\n' && c != '\r' -> Unit
            c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;")
            c == '"' -> append("&quot;"); else -> append(c)
        }
    }

    private fun hex(v: Long): String = v.toHexColor()

    private fun fmt(v: Float): String = ((v * 100f).toInt() / 100f).toString()

    fun exportSvg(layout: MapLayout, theme: MindTheme, structure: StructureType): String {
        val b = layout.bounds
        val sb = StringBuilder()
        val font = "font-family=\"'Segoe UI','PingFang SC','Microsoft YaHei','Noto Sans CJK SC',sans-serif\""
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${b.w.toInt()}\" height=\"${b.h.toInt()}\" viewBox=\"${fmt(b.x)} ${fmt(b.y)} ${fmt(b.w)} ${fmt(b.h)}\">\n")
        sb.append("<defs><linearGradient id=\"rootGrad\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"1\"><stop offset=\"0\" stop-color=\"${hex(theme.rootFillA)}\"/><stop offset=\"1\" stop-color=\"${hex(theme.rootFillB)}\"/></linearGradient></defs>\n")
        sb.append("<rect x=\"${fmt(b.x)}\" y=\"${fmt(b.y)}\" width=\"${fmt(b.w)}\" height=\"${fmt(b.h)}\" fill=\"${hex(theme.bg)}\"/>\n")

        val nodeMap = layout.nodes.associateBy { it.id }

        // decor
        for (d in layout.decor) {
            when (d.kind) {
                com.hellomind.app.layout.DecorKind.AXIS, com.hellomind.app.layout.DecorKind.SPINE ->
                    sb.append("<line x1=\"${fmt(d.x1)}\" y1=\"${fmt(d.y1)}\" x2=\"${fmt(d.x2)}\" y2=\"${fmt(d.y2)}\" stroke=\"${hex(theme.branchColor(0))}\" stroke-opacity=\"0.85\" stroke-width=\"5\" stroke-linecap=\"round\"/>\n")
                com.hellomind.app.layout.DecorKind.TABLE_COL ->
                    sb.append("<line x1=\"${fmt(d.x1)}\" y1=\"${fmt(d.y1)}\" x2=\"${fmt(d.x2)}\" y2=\"${fmt(d.y2)}\" stroke=\"${hex(theme.textSecondary)}\" stroke-opacity=\"0.28\" stroke-width=\"1.2\"/>\n")
                com.hellomind.app.layout.DecorKind.TABLE_ROW ->
                    sb.append("<line x1=\"${fmt(d.x1)}\" y1=\"${fmt(d.y1)}\" x2=\"${fmt(d.x2)}\" y2=\"${fmt(d.y2)}\" stroke=\"${hex(theme.textSecondary)}\" stroke-opacity=\"0.16\" stroke-width=\"1\"/>\n")
            }
        }

        // boundaries first
        for (f in layout.frames) if (!f.summary) appendFrameSvg(sb, f, theme, font)
        // edges
        for (e in layout.edges) {
            val from = nodeMap[e.from] ?: continue
            val to = nodeMap[e.to] ?: continue
            appendEdgeSvg(sb, e, from, to, theme)
        }
        // nodes
        for (n in layout.nodes) appendNodeSvg(sb, n, theme, structure, font)
        // summaries on top
        for (f in layout.frames) if (f.summary) appendFrameSvg(sb, f, theme, font)
        // links
        for (l in layout.links) {
            val color = hex(theme.branchColor(l.branch))
            val dx = l.x2 - l.x1
            val dy = l.y2 - l.y1
            val c1x = l.x1 + dx * 0.25f; val c1y = l.y1 + dy * 0.25f - 40f
            val c2x = l.x1 + dx * 0.75f; val c2y = l.y1 + dy * 0.75f - 40f
            sb.append("<path d=\"M${fmt(l.x1)} ${fmt(l.y1)} C${fmt(c1x)} ${fmt(c1y)} ${fmt(c2x)} ${fmt(c2y)} ${fmt(l.x2)} ${fmt(l.y2)}\" fill=\"none\" stroke=\"$color\" stroke-opacity=\"0.75\" stroke-width=\"2.2\" stroke-dasharray=\"9 7\"/>\n")
            val ang = atan2((l.y2 - c2y).toDouble(), (l.x2 - c2x).toDouble())
            val a1 = ang + 2.6
            val a2 = ang - 2.6
            val ah = 11f
            sb.append("<line x1=\"${fmt(l.x2)}\" y1=\"${fmt(l.y2)}\" x2=\"${fmt(l.x2 + (ah * cos(a1)).toFloat())}\" y2=\"${fmt(l.y2 + (ah * sin(a1)).toFloat())}\" stroke=\"$color\" stroke-width=\"2.2\" stroke-linecap=\"round\"/>\n")
            sb.append("<line x1=\"${fmt(l.x2)}\" y1=\"${fmt(l.y2)}\" x2=\"${fmt(l.x2 + (ah * cos(a2)).toFloat())}\" y2=\"${fmt(l.y2 + (ah * sin(a2)).toFloat())}\" stroke=\"$color\" stroke-width=\"2.2\" stroke-linecap=\"round\"/>\n")
            if (l.label.isNotBlank()) {
                val mx = l.x1 + dx / 2f; val my = l.y1 + dy / 2f - 40f
                val labelW = textWidthOf(l.label, 12f, true) + 16f
                sb.append("<rect x=\"${fmt(mx - labelW / 2f)}\" y=\"${fmt(my - 11f)}\" width=\"${fmt(labelW)}\" height=\"22\" rx=\"11\" fill=\"${hex(theme.chrome)}\" stroke=\"$color\" stroke-opacity=\"0.5\" stroke-width=\"1.2\"/>\n")
                sb.append("<text x=\"${fmt(mx)}\" y=\"${fmt(my + 4)}\" text-anchor=\"middle\" font-size=\"12\" font-weight=\"600\" fill=\"$color\" $font>${esc(l.label)}</text>\n")
            }
        }
        sb.append("</svg>\n")
        return sb.toString()
    }

    private fun appendEdgeSvg(sb: StringBuilder, e: MapEdge, from: MapNode, to: MapNode, theme: MindTheme) {
        val color = hex(theme.branchColor(if (e.branch < 0) 0 else e.branch))
        val width = when {
            e.kind == EdgeKind.FISHBONE || e.kind == EdgeKind.TIMELINE -> 4.2f
            e.depth <= 1 -> 3.6f
            else -> 2.3f
        }
        val horizontal = abs((to.x + to.w / 2) - (from.x + from.w / 2)) >= abs((to.y + to.h / 2) - (from.y + from.h / 2))
        var d = ""
        when (e.kind) {
            EdgeKind.CURVE -> d = if (horizontal) {
                val right = to.x + to.w / 2 >= from.x + from.w / 2
                val sx = if (right) from.x + from.w else from.x; val sy = from.y + from.h / 2
                val ex = if (right) to.x else to.x + to.w; val ey = to.y + to.h / 2
                val dx = (ex - sx) * 0.5f
                "M${fmt(sx)} ${fmt(sy)} C${fmt(sx + dx)} ${fmt(sy)} ${fmt(ex - dx)} ${fmt(ey)} ${fmt(ex)} ${fmt(ey)}"
            } else {
                val down = to.y + to.h / 2 >= from.y + from.h / 2
                val sx = from.x + from.w / 2; val sy = if (down) from.y + from.h else from.y
                val ex = to.x + to.w / 2; val ey = if (down) to.y else to.y + to.h
                val dy = (ey - sy) * 0.5f
                "M${fmt(sx)} ${fmt(sy)} C${fmt(sx)} ${fmt(sy + dy)} ${fmt(ex)} ${fmt(ey - dy)} ${fmt(ex)} ${fmt(ey)}"
            }
            EdgeKind.BRACKET -> {
                val right = to.x + to.w / 2 >= from.x + from.w / 2
                val sx = if (right) from.x + from.w else from.x; val sy = from.y + from.h / 2
                val ex = if (right) to.x else to.x + to.w; val ey = to.y + to.h / 2
                val mx = (sx + ex) / 2f
                d = "M${fmt(sx)} ${fmt(sy)} C${fmt(mx)} ${fmt(sy)} ${fmt(mx)} ${fmt(sy + (ey - sy) * 0.15f)} ${fmt(mx)} ${fmt((sy + ey) / 2f)} C${fmt(mx)} ${fmt(ey - (ey - sy) * 0.15f)} ${fmt(mx)} ${fmt(ey)} ${fmt(ex)} ${fmt(ey)}"
            }
            EdgeKind.ELBOW -> {
                val vertical = !(abs((to.x + to.w / 2) - (from.x + from.w / 2)) >= abs((to.y + to.h / 2) - (from.y + from.h / 2)) && from.depth == to.depth)
                d = if (!vertical) {
                    val right = to.x + to.w / 2 >= from.x + from.w / 2
                    val sx = if (right) from.x + from.w else from.x; val sy = from.y + from.h / 2
                    val ex = if (right) to.x else to.x + to.w; val ey = to.y + to.h / 2
                    val mx = (sx + ex) / 2f
                    "M${fmt(sx)} ${fmt(sy)} L${fmt(mx)} ${fmt(sy)} L${fmt(mx)} ${fmt(ey)} L${fmt(ex)} ${fmt(ey)}"
                } else {
                    val down = to.y + to.h / 2 >= from.y + from.h / 2
                    val sx = from.x + from.w / 2; val sy = if (down) from.y + from.h else from.y
                    val ex = to.x + to.w / 2; val ey = if (down) to.y else to.y + to.h
                    val my = sy + (ey - sy) * 0.55f
                    "M${fmt(sx)} ${fmt(sy)} L${fmt(sx)} ${fmt(my)} L${fmt(ex)} ${fmt(my)} L${fmt(ex)} ${fmt(ey)}"
                }
            }
            EdgeKind.STRAIGHT -> {
                val dp = (to.x + to.w / 2) - (from.x + from.w / 2)
                val dyv = (to.y + to.h / 2) - (from.y + from.h / 2)
                val sx: Float; val sy: Float; val ex: Float; val ey: Float
                if (abs(dp) >= abs(dyv)) {
                    sx = if (dp >= 0) from.x + from.w else from.x; sy = from.y + from.h / 2
                    ex = if (dp >= 0) to.x else to.x + to.w; ey = to.y + to.h / 2
                } else {
                    sx = from.x + from.w / 2; sy = if (dyv >= 0) from.y + from.h else from.y
                    ex = to.x + to.w / 2; ey = if (dyv >= 0) to.y else to.y + to.h
                }
                d = "M${fmt(sx)} ${fmt(sy)} L${fmt(ex)} ${fmt(ey)}"
            }
            EdgeKind.TIMELINE -> {
                val sx = from.x + from.w; val sy = from.y + from.h / 2f
                val cx = to.x + to.w / 2f
                val above = to.y + to.h / 2f < from.y + from.h / 2f
                val ey = if (above) to.y + to.h else to.y
                d = "M${fmt(sx)} ${fmt(sy)} L${fmt(cx)} ${fmt(sy)} L${fmt(cx)} ${fmt(ey)}"
            }
            EdgeKind.FISHBONE -> {
                val sp = e.start ?: return
                val ep = e.end ?: return
                d = "M${fmt(sp.x)} ${fmt(sp.y)} L${fmt(ep.x)} ${fmt(ep.y)}"
            }
        }
        if (d.isNotEmpty()) {
            sb.append("<path d=\"$d\" fill=\"none\" stroke=\"$color\" stroke-width=\"${fmt(width)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n")
        }
    }

    private fun appendNodeSvg(sb: StringBuilder, n: MapNode, theme: MindTheme, structure: StructureType, font: String) {
        val r = Renderer.cornerOf(n)
        val fill = Renderer.nodeFill(n, theme)
        val isRootGradient = n.depth == 0 && n.style?.fill == null
        sb.append("<g>")
        if (n.depth <= 1) {
            sb.append("<rect x=\"${fmt(n.x)}\" y=\"${fmt(n.y + 3f)}\" width=\"${fmt(n.w)}\" height=\"${fmt(n.h)}\" rx=\"${fmt(r)}\" fill=\"#000000\" fill-opacity=\"0.08\"/>")
        }
        val paint = if (isRootGradient) "url(#rootGrad)" else hex(fill)
        sb.append("<rect x=\"${fmt(n.x)}\" y=\"${fmt(n.y)}\" width=\"${fmt(n.w)}\" height=\"${fmt(n.h)}\" rx=\"${fmt(r)}\" fill=\"$paint\"")
        val border = Renderer.nodeBorderColor(n, theme)
        if (border != null) sb.append(" stroke=\"${hex(border)}\" stroke-opacity=\"0.55\" stroke-width=\"1.6\"")
        sb.append("/>")
        val textColor = hex(Renderer.nodeTextColor(n, theme))
        val lineH = n.fontSize * 1.34f
        val labelsH = if (n.labels.isNotEmpty()) 22f else 0f
        val taskH = if (n.task != null) 16f else 0f
        val contentH = n.lines.size * lineH + labelsH + taskH
        var ty = n.y + (n.h - contentH) / 2f
        val isTable = structure == StructureType.TREE_TABLE
        for (line in n.lines) {
            val baseline = ty + n.fontSize * 0.96f
            val w = if (n.bold) "600" else "400"
            // SVG anchors text itself: centering with text-anchor avoids depending on the
            // client's font metrics matching our own width estimate.
            val anchor = if (isTable) {
                "x=\"${fmt(n.x + 16f)}\""
            } else {
                "x=\"${fmt(n.x + n.w / 2f)}\" text-anchor=\"middle\""
            }
            sb.append("<text $anchor y=\"${fmt(baseline)}\" font-size=\"${fmt(n.fontSize)}\" font-weight=\"$w\" fill=\"$textColor\" $font xml:space=\"preserve\">${esc(line)}</text>\n")
            ty += lineH
        }
        if (n.labels.isNotEmpty()) {
            var lx = if (isTable) n.x + 16f else n.x + 12f
            val c = hex(theme.branchColor(if (n.branch < 0) 0 else n.branch))
            for (lb in n.labels) {
                val w = textWidthOf(lb, 11f, true) + 16f
                sb.append("<rect x=\"${fmt(lx)}\" y=\"${fmt(ty + 2f)}\" width=\"${fmt(w)}\" height=\"18\" rx=\"9\" fill=\"$c\" fill-opacity=\"0.14\"/>")
                sb.append("<text x=\"${fmt(lx + 8f)}\" y=\"${fmt(ty + 15f)}\" font-size=\"11\" font-weight=\"600\" fill=\"$c\" $font>${esc(lb)}</text>\n")
                lx += w + 6f
                if (lx > n.x + n.w - 30f) break
            }
            ty += labelsH
        }
        if (n.hasNote) {
            val c = hex(theme.branchColor(if (n.branch < 0) 0 else n.branch))
            sb.append("<circle cx=\"${fmt(n.x + n.w - 7f)}\" cy=\"${fmt(n.y + 7f)}\" r=\"3.2\" fill=\"$c\" fill-opacity=\"0.8\"/>\n")
        }
        if (n.collapsed && n.hiddenChildren > 0) {
            val c = hex(theme.branchColor(if (n.branch < 0) 0 else n.branch))
            val cx = n.x + n.w + 2f
            val cy = n.y + n.h / 2f
            sb.append("<circle cx=\"${fmt(cx)}\" cy=\"${fmt(cy)}\" r=\"11\" fill=\"$c\"/>\n")
            sb.append("<text x=\"${fmt(cx)}\" y=\"${fmt(cy + 3.5f)}\" text-anchor=\"middle\" font-size=\"10\" font-weight=\"700\" fill=\"#FFFFFF\" $font>+${n.hiddenChildren}</text>\n")
        }
        n.task?.let { t ->
            val c = hex(theme.branchColor(if (n.branch < 0) 0 else n.branch))
            val barW = max(24f, n.w - if (isTable) 32f else 28f).coerceAtMost((n.w - 8f).coerceAtLeast(8f))
            val barX = if (isTable) n.x + 16f else n.x + (n.w - barW) / 2f
            val barY = ty + 5f
            sb.append("<rect x=\"${fmt(barX)}\" y=\"${fmt(barY)}\" width=\"${fmt(barW)}\" height=\"5\" rx=\"2.5\" fill=\"$c\" fill-opacity=\"0.16\"/>")
            sb.append("<rect x=\"${fmt(barX)}\" y=\"${fmt(barY)}\" width=\"${fmt(barW * t.progress.coerceIn(0, 100) / 100f)}\" height=\"5\" rx=\"2.5\" fill=\"$c\"/>\n")
        }
        sb.append("</g>\n")
    }

    private fun appendFrameSvg(sb: StringBuilder, f: com.hellomind.app.layout.MapFrame, theme: MindTheme, font: String) {
        val color = hex(if (f.summary) theme.branchColor(1) else theme.branchColor(2))
        sb.append("<rect x=\"${fmt(f.x)}\" y=\"${fmt(f.y)}\" width=\"${fmt(f.w)}\" height=\"${fmt(f.h)}\" rx=\"18\" fill=\"$color\" fill-opacity=\"0.07\" stroke=\"$color\" stroke-opacity=\"0.8\" stroke-width=\"2\" stroke-dasharray=\"10 7\"/>\n")
        if (f.title.isNotBlank()) {
            val w = textWidthOf(f.title, 12f, true) + 18f
            sb.append("<rect x=\"${fmt(f.x + 10f)}\" y=\"${fmt(f.y - 26f)}\" width=\"${fmt(w)}\" height=\"22\" rx=\"11\" fill=\"$color\"/>")
            sb.append("<text x=\"${fmt(f.x + 19f)}\" y=\"${fmt(f.y - 11f)}\" font-size=\"12\" font-weight=\"600\" fill=\"#FFFFFF\" $font>${esc(f.title)}</text>\n")
        }
    }

    // ------------------------------------------------------------------ Minimal PDF (single raster page)

    private class ByteAcc {
        private var buf = ByteArray(1 shl 16)
        var len = 0
        private fun ensure(n: Int) { if (len + n > buf.size) buf = buf.copyOf(max(buf.size * 2, len + n)) }
        fun ascii(s: String) { val b = s.encodeToByteArray(); ensure(b.size); b.copyInto(buf, len); len += b.size }
        fun bytes(b: ByteArray) { ensure(b.size); b.copyInto(buf, len); len += b.size }
        fun toByteArray(): ByteArray = buf.copyOf(len)
    }

    private fun buildImagePdf(jpeg: ByteArray, pxW: Int, pxH: Int): ByteArray {
        val acc = ByteAcc()
        val offsets = IntArray(6)
        acc.ascii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        val pageW = pxW / 2f
        val pageH = pxH / 2f

        offsets[1] = acc.len
        acc.ascii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        offsets[2] = acc.len
        acc.ascii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
        offsets[3] = acc.len
        acc.ascii("3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${fmt(pageW)} ${fmt(pageH)}] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n")
        offsets[4] = acc.len
        acc.ascii("4 0 obj\n<< /Type /XObject /Subtype /Image /Width $pxW /Height $pxH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
        acc.bytes(jpeg)
        acc.ascii("\nendstream\nendobj\n")
        val content = "q ${fmt(pageW)} 0 0 ${fmt(pageH)} 0 0 cm /Im0 Do Q"
        offsets[5] = acc.len
        acc.ascii("5 0 obj\n<< /Length ${content.length} >>\nstream\n$content\nendstream\nendobj\n")
        val xref = acc.len
        acc.ascii("xref\n0 6\n0000000000 65535 f \n")
        for (i in 1..5) acc.ascii(offsets[i].toString().padStart(10, '0') + " 00000 n \n")
        acc.ascii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return acc.toByteArray()
    }
}
