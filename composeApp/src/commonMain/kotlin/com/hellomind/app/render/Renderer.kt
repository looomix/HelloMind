package com.hellomind.app.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hellomind.app.layout.DecorKind
import com.hellomind.app.layout.EdgeKind
import com.hellomind.app.layout.MapEdge
import com.hellomind.app.layout.MapFrame
import com.hellomind.app.layout.MapLayout
import com.hellomind.app.layout.MapLink
import com.hellomind.app.layout.MapNode
import com.hellomind.app.layout.Pt
import com.hellomind.app.layout.RectF
import com.hellomind.app.model.MindTheme
import com.hellomind.app.model.StructureType
import com.hellomind.app.model.parseHexColor
import com.hellomind.app.model.toColor
import com.hellomind.app.model.withAlpha
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class DrawOptions(
    val selectedIds: Set<String> = emptySet(),
    val editingId: String? = null,
    val searchMatch: Set<String> = emptySet(),
    val showBackground: Boolean = true,
    val structure: StructureType = StructureType.MINDMAP,
    val viewport: RectF? = null
)

object Renderer {

    fun nodeFill(node: MapNode, theme: MindTheme): Long {
        node.style?.fill?.let { parseHexColor(it) }?.let { return it }
        return when {
            node.depth == 0 -> theme.rootFillA
            node.depth == 1 -> theme.branchColor(node.branch)
            else -> theme.nodeFill
        }
    }

    fun nodeTextColor(node: MapNode, theme: MindTheme): Long {
        node.style?.textColor?.let { parseHexColor(it) }?.let { return it }
        return when (node.depth) {
            0 -> theme.rootText
            1 -> theme.level1Text
            else -> theme.nodeText
        }
    }

    fun nodeBorderColor(node: MapNode, theme: MindTheme): Long? = when {
        node.depth <= 1 -> null
        else -> theme.branchColor(node.branch)
    }

    fun cornerOf(node: MapNode): Float = when (node.depth) { 0 -> 26f; 1 -> 14f; else -> 11f }
}

fun DrawScope.drawMindMap(
    layout: MapLayout,
    theme: MindTheme,
    measurer: TextMeasurer,
    options: DrawOptions = DrawOptions()
) {
    val b = layout.bounds
    val vp = options.viewport
    if (options.showBackground) {
        drawRect(color = theme.bg.toColor(), topLeft = Offset(b.x, b.y), size = Size(b.w, b.h))
        drawDotGrid(theme, b, 28f, vp)
    }
    fun visible(r: RectF): Boolean = vp == null || vp.intersects(r)
    drawDecor(layout, theme)
    // edges: only those whose two endpoints are (nearly) on screen
    for (e in layout.edges) {
        val from = layout.node(e.from) ?: continue
        val to = layout.node(e.to) ?: continue
        val er = RectF(
            min(from.x, to.x), min(from.y, to.y),
            abs(to.x - from.x) + max(from.w, to.w), abs(to.y - from.y) + max(from.h, to.h)
        )
        if (!visible(er)) continue
        drawEdge(e, from, to, theme)
    }
    // frames (boundaries behind nodes)
    for (f in layout.frames) {
        if (f.summary) continue
        if (visible(RectF(f.x, f.y, f.w, f.h))) drawFrame(f, theme, measurer)
    }
    // nodes
    for (n in layout.nodes) {
        if (visible(RectF(n.x, n.y, n.w, n.h))) drawNode(n, theme, measurer, options)
    }
    for (f in layout.frames) {
        if (!f.summary) continue
        if (visible(RectF(f.x, f.y, f.w, f.h))) drawFrame(f, theme, measurer)
    }
    for (l in layout.links) {
        val lr = RectF(min(l.x1, l.x2), min(l.y1, l.y2) - 60f, abs(l.x2 - l.x1) + 1f, abs(l.y2 - l.y1) + 120f)
        if (visible(lr)) drawLink(l, theme, measurer)
    }
}

private fun DrawScope.drawDotGrid(theme: MindTheme, b: RectF, step: Float, viewport: RectF? = null) {
    val dot = theme.bgDot.toColor()
    val area = if (viewport == null) b else {
        val x0 = max(b.x, viewport.x)
        val y0 = max(b.y, viewport.y)
        val x1 = min(b.right, viewport.right)
        val y1 = min(b.bottom, viewport.bottom)
        if (x0 > x1 || y0 > y1) return
        RectF(x0, y0, x1 - x0, y1 - y0)
    }
    var x = floor(area.x / step) * step
    while (x <= area.right) {
        var y = floor(area.y / step) * step
        while (y <= area.bottom) {
            drawCircle(dot, radius = 1.5f, center = Offset(x, y))
            y += step
        }
        x += step
    }
}

private fun DrawScope.drawDecor(layout: MapLayout, theme: MindTheme) {
    if (layout.decor.isEmpty()) return
    val lineSoft = theme.textSecondary.toColor().copy(alpha = 0.28f)
    for (d in layout.decor) {
        when (d.kind) {
            DecorKind.AXIS, DecorKind.SPINE -> {
                val c = theme.branchColor(0).toColor()
                drawLine(c.copy(alpha = 0.85f), Offset(d.x1, d.y1), Offset(d.x2, d.y2), strokeWidth = 5f, cap = StrokeCap.Round)
            }
            DecorKind.TABLE_COL -> drawLine(lineSoft, Offset(d.x1, d.y1), Offset(d.x2, d.y2), strokeWidth = 1.2f)
            DecorKind.TABLE_ROW -> drawLine(lineSoft.copy(alpha = 0.16f), Offset(d.x1, d.y1), Offset(d.x2, d.y2), strokeWidth = 1f)
        }
    }
}

private fun DrawScope.drawEdge(e: MapEdge, from: MapNode, to: MapNode, theme: MindTheme) {
    val color = theme.branchColor(if (e.branch < 0) 0 else e.branch).toColor().copy(alpha = 0.92f)
    val width = when {
        e.kind == EdgeKind.FISHBONE || e.kind == EdgeKind.TIMELINE -> 4.2f
        e.depth <= 1 -> 3.6f
        else -> 2.3f
    }
    val path = Path()
    var dotStart: Offset? = null
    when (e.kind) {
        EdgeKind.CURVE -> {
            val horizontal = abs((to.x + to.w / 2) - (from.x + from.w / 2)) >= abs((to.y + to.h / 2) - (from.y + from.h / 2))
            if (horizontal) {
                val right = to.x + to.w / 2 >= from.x + from.w / 2
                val sp = Offset(if (right) from.x + from.w else from.x, from.y + from.h / 2)
                val ep = Offset(if (right) to.x else to.x + to.w, to.y + to.h / 2)
                val dx = (ep.x - sp.x) * 0.5f
                path.moveTo(sp.x, sp.y)
                path.cubicTo(sp.x + dx, sp.y, ep.x - dx, ep.y, ep.x, ep.y)
            } else {
                val down = to.y + to.h / 2 >= from.y + from.h / 2
                val sp = Offset(from.x + from.w / 2, if (down) from.y + from.h else from.y)
                val ep = Offset(to.x + to.w / 2, if (down) to.y else to.y + to.h)
                val dy = (ep.y - sp.y) * 0.5f
                path.moveTo(sp.x, sp.y)
                path.cubicTo(sp.x, sp.y + dy, ep.x, ep.y - dy, ep.x, ep.y)
            }
        }
        EdgeKind.BRACKET -> {
            val right = to.x + to.w / 2 >= from.x + from.w / 2
            val sp = Offset(if (right) from.x + from.w else from.x, from.y + from.h / 2)
            val ep = Offset(if (right) to.x else to.x + to.w, to.y + to.h / 2)
            val midX = (sp.x + ep.x) / 2f
            path.moveTo(sp.x, sp.y)
            path.cubicTo(midX, sp.y, midX, sp.y + (ep.y - sp.y) * 0.15f, midX, (sp.y + ep.y) / 2f)
            path.cubicTo(midX, ep.y - (ep.y - sp.y) * 0.15f, midX, ep.y, ep.x, ep.y)
        }
        EdgeKind.ELBOW -> {
            val horizontal = abs((to.x + to.w / 2) - (from.x + from.w / 2)) >= abs((to.y + to.h / 2) - (from.y + from.h / 2)) && from.depth == to.depth
            if (horizontal) {
                val right = to.x + to.w / 2 >= from.x + from.w / 2
                val sp = Offset(if (right) from.x + from.w else from.x, from.y + from.h / 2)
                val ep = Offset(if (right) to.x else to.x + to.w, to.y + to.h / 2)
                val mx = (sp.x + ep.x) / 2f
                path.moveTo(sp.x, sp.y); path.lineTo(mx, sp.y); path.lineTo(mx, ep.y); path.lineTo(ep.x, ep.y)
            } else {
                val down = to.y + to.h / 2 >= from.y + from.h / 2
                val sp = Offset(from.x + from.w / 2, if (down) from.y + from.h else from.y)
                val ep = Offset(to.x + to.w / 2, if (down) to.y else to.y + to.h)
                val my = sp.y + (ep.y - sp.y) * 0.55f
                path.moveTo(sp.x, sp.y); path.lineTo(sp.x, my); path.lineTo(ep.x, my); path.lineTo(ep.x, ep.y)
            }
        }
        EdgeKind.STRAIGHT -> {
            val sp = edgeAnchor(from, to)
            val ep = edgeAnchor(to, from)
            path.moveTo(sp.x, sp.y); path.lineTo(ep.x, ep.y)
        }
        EdgeKind.TIMELINE -> {
            val sp = Offset(from.x + from.w, from.y + from.h / 2f)
            val cx = to.x + to.w / 2f
            val above = to.y + to.h / 2f < from.y + from.h / 2f
            val ey = if (above) to.y + to.h else to.y
            path.moveTo(sp.x, sp.y); path.lineTo(cx, sp.y); path.lineTo(cx, ey)
            dotStart = Offset(cx, sp.y)
        }
        EdgeKind.FISHBONE -> {
            val sp = e.start?.let { Offset(it.x, it.y) } ?: Offset(from.x + from.w, from.y + from.h / 2f)
            val ep = e.end?.let { Offset(it.x, it.y) } ?: Offset(to.x + to.w / 2f, to.y)
            path.moveTo(sp.x, sp.y); path.lineTo(ep.x, ep.y)
            dotStart = Offset(sp.x, sp.y)
        }
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    dotStart?.let { drawCircle(color, radius = 4.5f, center = it) }
}

private fun edgeAnchor(self: MapNode, other: MapNode): Offset {
    val dx = (other.x + other.w / 2) - (self.x + self.w / 2)
    val dy = (other.y + other.h / 2) - (self.y + self.h / 2)
    return if (abs(dx) >= abs(dy)) {
        Offset(if (dx >= 0) self.x + self.w else self.x, self.y + self.h / 2)
    } else {
        Offset(self.x + self.w / 2, if (dy >= 0) self.y + self.h else self.y)
    }
}

private fun DrawScope.drawFrame(f: MapFrame, theme: MindTheme, measurer: TextMeasurer) {
    val color = if (f.summary) theme.branchColor(1).toColor() else theme.branchColor(2).toColor()
    val topLeft = Offset(f.x, f.y)
    val sz = Size(f.w, f.h)
    val radius = CornerRadius(18f, 18f)
    drawRoundRect(color.copy(alpha = 0.07f), topLeft, sz, radius)
    drawRoundRect(
        color.copy(alpha = 0.8f), topLeft, sz, radius,
        style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f))
    )
    if (f.title.isNotBlank()) {
        // World units are density-independent pixels: divide by the draw density so the
        // rendered type size matches the layout's measurements on HiDPI screens.
        val style = TextStyle(color = Color.White, fontSize = (12f / density).sp, fontWeight = FontWeight.SemiBold)
        val layoutResult = measurer.measure(f.title, style)
        val tw = layoutResult.size.width.toFloat() + 18f
        val th = 22f
        val chipX = f.x + 10f
        val chipY = f.y - th - 4f
        drawRoundRect(color, Offset(chipX, chipY), Size(tw, th), CornerRadius(11f, 11f))
        drawText(layoutResult, topLeft = Offset(chipX + 9f, chipY + 3f))
    }
}

private fun DrawScope.drawLink(l: MapLink, theme: MindTheme, measurer: TextMeasurer) {
    val color = theme.branchColor(l.branch).toColor()
    val s = Offset(l.x1, l.y1)
    val e = Offset(l.x2, l.y2)
    val dx = e.x - s.x
    val dy = e.y - s.y
    val path = Path()
    path.moveTo(s.x, s.y)
    val cx1 = s.x + dx * 0.25f
    val cy1 = s.y + dy * 0.25f - 40f
    val cx2 = s.x + dx * 0.75f
    val cy2 = s.y + dy * 0.75f - 40f
    path.cubicTo(cx1, cy1, cx2, cy2, e.x, e.y)
    drawPath(path, color.copy(alpha = 0.75f), style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)))
    // arrow head
    val ang = kotlin.math.atan2((e.y - cy2).toDouble(), (e.x - cx2).toDouble())
    val a1 = ang + 2.6
    val a2 = ang - 2.6
    val ah = 11f
    drawLine(color, e, Offset(e.x + (ah * kotlin.math.cos(a1)).toFloat(), e.y + (ah * kotlin.math.sin(a1)).toFloat()), strokeWidth = 2.2f, cap = StrokeCap.Round)
    drawLine(color, e, Offset(e.x + (ah * kotlin.math.cos(a2)).toFloat(), e.y + (ah * kotlin.math.sin(a2)).toFloat()), strokeWidth = 2.2f, cap = StrokeCap.Round)
    if (l.label.isNotBlank()) {
        val style = TextStyle(color = color, fontSize = (12f / density).sp, fontWeight = FontWeight.SemiBold)
        val res = measurer.measure(l.label, style)
        val mx = s.x + dx / 2f
        val my = s.y + dy / 2f - 40f
        val w = res.size.width.toFloat() + 16f
        val h = 22f
        drawRoundRect(theme.chrome.toColor(), Offset(mx - w / 2, my - h / 2), Size(w, h), CornerRadius(11f, 11f))
        drawRoundRect(color.copy(alpha = 0.5f), Offset(mx - w / 2, my - h / 2), Size(w, h), CornerRadius(11f, 11f), style = Stroke(1.2f))
        drawText(res, topLeft = Offset(mx - res.size.width / 2f, my - res.size.height / 2f + 1f))
    }
}

private fun DrawScope.drawNode(n: MapNode, theme: MindTheme, measurer: TextMeasurer, options: DrawOptions) {
    val radius = Renderer.cornerOf(n)
    val topLeft = Offset(n.x, n.y)
    val size = Size(n.w, n.h)

    // frame / shadow
    if (n.depth <= 1) {
        drawRoundRect(
            color = Color(0x14000000), topLeft = Offset(n.x, n.y + 3f), size = size,
            cornerRadius = CornerRadius(radius, radius)
        )
    }

    val fillLong = Renderer.nodeFill(n, theme)
    val customFill = n.style?.fill != null
    val rootGradient = n.depth == 0 && !customFill
    if (rootGradient) {
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(theme.rootFillA.toColor(), theme.rootFillB.toColor()),
                start = Offset(n.x, n.y), end = Offset(n.x + n.w, n.y + n.h)
            ),
            topLeft = topLeft, size = size, cornerRadius = CornerRadius(radius, radius)
        )
    } else {
        drawRoundRect(fillLong.toColor(), topLeft, size, CornerRadius(radius, radius))
    }
    val border = Renderer.nodeBorderColor(n, theme)
    if (border != null) {
        drawRoundRect(
            border.withAlpha(0.55f).toColor(), topLeft, size, CornerRadius(radius, radius),
            style = Stroke(width = 1.6f)
        )
    }

    // text block metrics
    val lineH = n.fontSize * 1.34f
    val linesH = n.lines.size * lineH
    val labelsH = if (n.labels.isNotEmpty()) 22f else 0f
    val taskH = if (n.task != null) 16f else 0f
    val contentH = linesH + labelsH + taskH
    var ty = n.y + (n.h - contentH) / 2f
    val isTable = options.structure == StructureType.TREE_TABLE
    val textAlignCenter = !isTable
    val padLeft = if (isTable) 16f else 0f

    if (options.editingId != n.id) {
        val textColor = Renderer.nodeTextColor(n, theme).toColor()
        val style = TextStyle(
            color = textColor,
            fontSize = (n.fontSize / density).sp,
            fontWeight = if (n.bold) FontWeight.SemiBold else FontWeight.Normal
        )
        for (line in n.lines) {
            val lw = com.hellomind.app.layout.textWidthOf(line, n.fontSize, n.bold)
            val lx = if (textAlignCenter) n.x + (n.w - lw) / 2f else n.x + padLeft
            // Pre-lay-out the line and draw from the cached TextLayoutResult. Drawing the
            // paragraph inside a scaled canvas transform directly from the measurer can
            // misplace glyphs on some Skiko/Skia builds; an explicit layout keeps every
            // line crisp and correctly aligned at any zoom level.
            val layoutResult = measurer.measure(line, style)
            drawText(layoutResult, topLeft = Offset(lx, ty))
            ty += lineH
        }
    } else {
        ty += linesH
    }

    // labels
    if (n.labels.isNotEmpty()) {
        val chipText = theme.branchColor(if (n.branch < 0) 0 else n.branch).toColor()
        var lx = if (textAlignCenter) n.x + 12f else n.x + padLeft
        val chipY = ty + 2f
        for (lb in n.labels) {
            val st = TextStyle(color = chipText, fontSize = (11f / density).sp, fontWeight = FontWeight.SemiBold)
            val res = measurer.measure(lb, st)
            val w = res.size.width + 16f
            drawRoundRect(chipText.copy(alpha = 0.14f), Offset(lx, chipY), Size(w, 18f), CornerRadius(9f, 9f))
            drawText(res, topLeft = Offset(lx + 8f, chipY + 1f))
            lx += w + 6f
            if (lx > n.x + n.w - 30f) break
        }
        ty += labelsH
    }

    // task bar
    n.task?.let { task ->
        val barW = max(24f, n.w - if (isTable) 32f else 28f).coerceAtMost((n.w - 8f).coerceAtLeast(8f))
        val barX = if (textAlignCenter) n.x + (n.w - barW) / 2f else n.x + padLeft
        val barY = ty + 5f
        val bc = theme.branchColor(if (n.branch < 0) 0 else n.branch).toColor()
        drawRoundRect(bc.copy(alpha = 0.16f), Offset(barX, barY), Size(barW, 5f), CornerRadius(2.5f, 2.5f))
        drawRoundRect(bc, Offset(barX, barY), Size(barW * task.progress.coerceIn(0, 100) / 100f, 5f), CornerRadius(2.5f, 2.5f))
    }

    // note indicator
    if (n.hasNote) {
        drawCircle(theme.branchColor(if (n.branch < 0) 0 else n.branch).toColor().copy(alpha = 0.8f), 3.2f, Offset(n.x + n.w - 7f, n.y + 7f))
    }
    // collapsed badge
    if (n.collapsed && n.hiddenChildren > 0) {
        val bc = theme.branchColor(if (n.branch < 0) 0 else n.branch).toColor()
        val cx = n.x + n.w + 2f
        val cy = n.y + n.h / 2f
        drawCircle(bc, 11f, Offset(cx, cy))
        val st = TextStyle(color = Color.White, fontSize = (10f / density).sp, fontWeight = FontWeight.Bold)
        val label = "+${n.hiddenChildren}"
        val res = measurer.measure(label, st)
        drawText(res, topLeft = Offset(cx - res.size.width / 2f, cy - res.size.height / 2f))
    }

    // states
    if (n.id in options.searchMatch) {
        drawRoundRect(
            Color(0xFFF59E0B), topLeft, size, CornerRadius(radius, radius),
            style = Stroke(width = 3.4f)
        )
    }
    if (n.id in options.selectedIds || options.editingId == n.id) {
        val sel = theme.selection.toColor()
        drawRoundRect(sel.copy(alpha = 0.16f), Offset(n.x - 5f, n.y - 5f), Size(n.w + 10f, n.h + 10f), CornerRadius(radius + 4f, radius + 4f), style = Stroke(6f))
        drawRoundRect(sel, Offset(n.x - 2.5f, n.y - 2.5f), Size(n.w + 5f, n.h + 5f), CornerRadius(radius + 2.5f, radius + 2.5f), style = Stroke(2.4f))
    }
}

/** Draw a layout scaled into a target rectangle (used for template thumbnails). */
fun DrawScope.drawMapThumbnail(layout: MapLayout, theme: MindTheme, measurer: TextMeasurer, area: Rect, opts: DrawOptions = DrawOptions()) {
    val b = layout.bounds
    if (b.w <= 0f || b.h <= 0f) return
    val scale = min(area.width / b.w, area.height / b.h)
    val dx = area.left + (area.width - b.w * scale) / 2f - b.x * scale
    val dy = area.top + (area.height - b.h * scale) / 2f - b.y * scale
    clipRect(area.left, area.top, area.right, area.bottom) {
        withTransform({
            translate(dx, dy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawMindMap(layout, theme, measurer, opts.copy(showBackground = false, selectedIds = emptySet(), editingId = null, structure = layout.structure))
        }
    }
}
