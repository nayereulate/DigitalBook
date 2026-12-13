package com.digitalbook.notes.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.digitalbook.notes.data.ImageStore
import com.digitalbook.notes.data.Page
import com.digitalbook.notes.data.PageStyle
import com.digitalbook.notes.data.PlacedImage
import com.digitalbook.notes.data.PlacedNote
import com.digitalbook.notes.data.StrokeData
import kotlin.math.roundToInt

/** Physical size of a millimeter on this screen, for millimeter paper. Set from the UI. */
internal object PaperMetrics {
    var pxPerMm = 6f
}

/** Colors offered for page bookmarks. */
internal val BOOKMARK_COLORS = listOf(0xFFE53935L, 0xFFFB8C00L, 0xFFFDD835L, 0xFF43A047L, 0xFF1E88E5L, 0xFF8E24AAL)

internal val PageStyle.label: String
    get() = when (this) {
        PageStyle.BLANK -> "Liso"
        PageStyle.LINES -> "Rayas"
        PageStyle.GRID -> "Cuadros"
        PageStyle.DOTS -> "Puntos"
        PageStyle.MILLIMETER -> "Milímetro"
        PageStyle.STAFF -> "Música"
        PageStyle.CORNELL -> "Cornell"
        PageStyle.CALLIGRAPHY -> "Caligrafía"
    }

/** Paper color plus its printed pattern. */
internal fun DrawScope.drawPageBackground(style: PageStyle, dark: Boolean) {
    drawRect(paperColor(dark))
    val lineColor = if (dark) Color(0x30FFFFFF) else Color(0x1F1A1A1A)
    val strongLine = if (dark) Color(0x55FFFFFF) else Color(0x401A1A1A)
    val dotColor = if (dark) Color(0x55FFFFFF) else Color(0x3D1A1A1A)
    val accent = if (dark) Color(0x66EF9A9A) else Color(0x66D32F2F)
    val lineWidth = 1.dp.toPx()
    fun hLines(spacing: Float, from: Float = spacing, to: Float = size.height, color: Color = lineColor) {
        var y = from
        while (y < to) {
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = lineWidth)
            y += spacing
        }
    }
    when (style) {
        PageStyle.BLANK -> Unit
        PageStyle.LINES -> hLines(44.dp.toPx())
        PageStyle.GRID -> {
            val spacing = 40.dp.toPx()
            hLines(spacing)
            var x = spacing
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = lineWidth)
                x += spacing
            }
        }
        PageStyle.DOTS -> {
            val spacing = 36.dp.toPx()
            val dotRadius = 1.8.dp.toPx()
            var y = spacing
            while (y < size.height) {
                var x = spacing
                while (x < size.width) {
                    drawCircle(dotColor, radius = dotRadius, center = Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }
        PageStyle.MILLIMETER -> {
            val mm = PaperMetrics.pxPerMm
            val fine = if (dark) Color(0x2280CBC4) else Color(0x2600897B)
            val mid = if (dark) Color(0x4480CBC4) else Color(0x4D00897B)
            val bold = if (dark) Color(0x7780CBC4) else Color(0x8000897B)
            var i = 0
            var x = 0f
            while (x < size.width) {
                val c = when { i % 10 == 0 -> bold; i % 5 == 0 -> mid; else -> fine }
                drawLine(c, Offset(x, 0f), Offset(x, size.height), strokeWidth = if (i % 10 == 0) lineWidth * 1.3f else lineWidth * 0.7f)
                x += mm; i++
            }
            i = 0
            var y = 0f
            while (y < size.height) {
                val c = when { i % 10 == 0 -> bold; i % 5 == 0 -> mid; else -> fine }
                drawLine(c, Offset(0f, y), Offset(size.width, y), strokeWidth = if (i % 10 == 0) lineWidth * 1.3f else lineWidth * 0.7f)
                y += mm; i++
            }
        }
        PageStyle.STAFF -> {
            val gap = 10.dp.toPx()
            val margin = 24.dp.toPx()
            var top = 72.dp.toPx()
            while (top + gap * 4 < size.height - 40.dp.toPx()) {
                for (k in 0..4) {
                    val y = top + k * gap
                    drawLine(strongLine, Offset(margin, y), Offset(size.width - margin, y), strokeWidth = lineWidth)
                }
                drawLine(strongLine, Offset(margin, top), Offset(margin, top + gap * 4), strokeWidth = lineWidth * 1.5f)
                drawLine(strongLine, Offset(size.width - margin, top), Offset(size.width - margin, top + gap * 4), strokeWidth = lineWidth * 1.5f)
                top += gap * 4 + 64.dp.toPx()
            }
        }
        PageStyle.CORNELL -> {
            val header = 110.dp.toPx()
            val summary = size.height * 0.78f
            hLines(40.dp.toPx(), from = header + 40.dp.toPx(), to = summary)
            hLines(40.dp.toPx(), from = summary + 40.dp.toPx())
            drawLine(strongLine, Offset(0f, header), Offset(size.width, header), strokeWidth = lineWidth * 2f)
            drawLine(strongLine, Offset(0f, summary), Offset(size.width, summary), strokeWidth = lineWidth * 2f)
            drawLine(accent, Offset(size.width * 0.3f, header), Offset(size.width * 0.3f, summary), strokeWidth = lineWidth * 1.5f)
        }
        PageStyle.CALLIGRAPHY -> {
            val row = 84.dp.toPx()
            val xHeight = 22.dp.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            var base = 110.dp.toPx()
            while (base < size.height - 20.dp.toPx()) {
                drawLine(lineColor, Offset(0f, base - xHeight * 2), Offset(size.width, base - xHeight * 2), strokeWidth = lineWidth)
                drawLine(lineColor, Offset(0f, base - xHeight), Offset(size.width, base - xHeight), strokeWidth = lineWidth, pathEffect = dash)
                drawLine(strongLine, Offset(0f, base), Offset(size.width, base), strokeWidth = lineWidth * 1.4f)
                drawLine(lineColor, Offset(0f, base + xHeight), Offset(size.width, base + xHeight), strokeWidth = lineWidth, pathEffect = dash)
                base += row
            }
        }
    }
}

/** Photos and sticky notes (they sit on the paper, under the ink), plus the bookmark ribbon. */
internal fun DrawScope.drawPageUnderlay(images: List<PlacedImage>, notes: List<PlacedNote>, bookmark: Long) {
    images.forEach { im ->
        val bitmap = ImageStore.bitmap(im.fileName)
        if (bitmap != null) {
            drawImage(
                bitmap,
                dstOffset = IntOffset(im.left.roundToInt(), im.top.roundToInt()),
                dstSize = IntSize(im.width.roundToInt().coerceAtLeast(1), im.height.roundToInt().coerceAtLeast(1))
            )
        } else {
            drawRect(Color(0x22000000), Offset(im.left, im.top), Size(im.width, im.height))
        }
    }
    notes.forEach { drawPlacedNote(it) }
    if (bookmark != 0L) drawBookmarkRibbon(Color(bookmark))
}

/** A fabric bookmark hanging from the top edge, near the right corner. */
internal fun DrawScope.drawBookmarkRibbon(color: Color) {
    val w = 22.dp.toPx()
    val h = 52.dp.toPx()
    val x = size.width - 64.dp.toPx()
    val path = Path().apply {
        moveTo(x, 0f)
        lineTo(x + w, 0f)
        lineTo(x + w, h)
        lineTo(x + w / 2f, h - w * 0.45f)
        lineTo(x, h)
        close()
    }
    drawPath(path, color)
}

internal fun DrawScope.drawInk(strokes: List<StrokeData>, pending: StrokeData?, dark: Boolean) {
    strokes.forEach { drawStrokeData(it, dark) }
    pending?.let { drawStrokeData(it, dark) }
}

/**
 * The whole page as a picture, for export. Ink is drawn on its own layer so the eraser
 * only removes ink, exactly like on screen. Always light paper.
 */
internal fun renderPageBitmap(
    page: Page,
    style: PageStyle,
    widthPx: Int,
    heightPx: Int,
    density: Density,
    scale: Float = 1f,
    dark: Boolean = false
): ImageBitmap {
    val size = Size(widthPx.toFloat(), heightPx.toFloat())
    val outW = (widthPx * scale).roundToInt().coerceAtLeast(1)
    val outH = (heightPx * scale).roundToInt().coerceAtLeast(1)
    val ink = ImageBitmap(outW, outH)
    val result = ImageBitmap(outW, outH)
    val scope = CanvasDrawScope()
    val inkCanvas = Canvas(ink).apply { scale(scale, scale) }
    scope.draw(density, LayoutDirection.Ltr, inkCanvas, size) { drawInk(page.strokes, null, dark) }
    val canvas = Canvas(result).apply { scale(scale, scale) }
    scope.draw(density, LayoutDirection.Ltr, canvas, size) {
        drawPageBackground(style, dark)
        drawPageUnderlay(page.images, page.notes, page.bookmark)
    }
    // Ink goes on top at output resolution (the canvas is no longer scaled).
    Canvas(result).drawImage(ink, Offset.Zero, androidx.compose.ui.graphics.Paint())
    return result
}
