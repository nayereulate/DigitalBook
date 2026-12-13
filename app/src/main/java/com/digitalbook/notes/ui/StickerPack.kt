package com.digitalbook.notes.ui

import androidx.compose.ui.geometry.Offset
import com.digitalbook.notes.data.BrushType
import com.digitalbook.notes.data.Sticker
import com.digitalbook.notes.data.StickerKind
import com.digitalbook.notes.data.StrokeData
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Stickers that come with the app, drawn in code. They're added to the user's collection
 * once, so they can be deleted like any other.
 */
internal object StickerPack {

    fun create(): List<Sticker> {
        var t = 1L
        fun drawing(id: String, w: Float, h: Float, vararg strokes: StrokeData) =
            Sticker("builtin-$id", StickerKind.DRAWING, 0xFFFFFFFFL, strokes.toList(), w, h, t++)
        fun note(id: String, argb: Long, vararg strokes: StrokeData) =
            Sticker("builtin-$id", StickerKind.NOTE, argb, strokes.toList(), 1000f, 1000f, t++)

        val red = 0xFFE53935L
        val blue = 0xFF1565C0L
        val green = 0xFF2E7D32L
        val ink = 0xFF1A1A1AL

        return listOf(
            // Notes
            note(
                "pendientes", 0xFFFFF59DL,
                *(0..2).flatMap { i ->
                    val y = 330f + i * 210f
                    listOf(
                        stroke(ink, 10f, poly(listOf(Offset(110f, y - 45f), Offset(200f, y - 45f), Offset(200f, y + 45f), Offset(110f, y + 45f), Offset(110f, y - 45f)))),
                        stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(260f, y), Offset(880f, y))))
                    )
                }.toTypedArray(),
                stroke(ink, 12f, poly(listOf(Offset(110f, 170f), Offset(560f, 170f))), BrushType.MARKER)
            ),
            note(
                "importante", 0xFFF8BBD0L,
                stroke(red, 34f, poly(listOf(Offset(190f, 260f), Offset(190f, 560f))), BrushType.MARKER),
                stroke(red, 40f, listOf(Offset(190f, 690f))),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(330f, 320f), Offset(880f, 320f)))),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(330f, 500f), Offset(880f, 500f)))),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(330f, 680f), Offset(760f, 680f))))
            ),
            note(
                "idea", 0xFFB3E5FCL,
                stroke(0xFFF9A825L, 16f, star(Offset(220f, 300f), 120f), BrushType.MARKER),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(400f, 300f), Offset(880f, 300f)))),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(130f, 520f), Offset(880f, 520f)))),
                stroke(0xFF9E9E9EL, 8f, poly(listOf(Offset(130f, 700f), Offset(700f, 700f))))
            ),
            // Drawings
            drawing("estrella", 520f, 500f, stroke(0xFFF9A825L, 22f, star(Offset(260f, 265f), 230f), BrushType.MARKER)),
            drawing("corazon", 520f, 480f, stroke(red, 22f, heart(Offset(260f, 230f), 13f), BrushType.MARKER)),
            drawing("check", 520f, 420f, stroke(green, 40f, poly(listOf(Offset(50f, 220f), Offset(190f, 360f), Offset(470f, 60f))))),
            drawing(
                "flecha", 640f, 300f,
                stroke(blue, 26f, poly(listOf(Offset(40f, 150f), Offset(560f, 150f)))),
                stroke(blue, 26f, poly(listOf(Offset(430f, 40f), Offset(580f, 150f), Offset(430f, 260f))))
            ),
            drawing(
                "alerta", 480f, 480f,
                stroke(red, 18f, circle(Offset(240f, 240f), 200f)),
                stroke(red, 30f, poly(listOf(Offset(240f, 120f), Offset(240f, 280f)))),
                stroke(red, 36f, listOf(Offset(240f, 360f)))
            ),
            drawing(
                "carita", 500f, 500f,
                stroke(0xFFFB8C00L, 18f, circle(Offset(250f, 250f), 210f)),
                stroke(0xFFFB8C00L, 34f, listOf(Offset(180f, 200f))),
                stroke(0xFFFB8C00L, 34f, listOf(Offset(320f, 200f))),
                stroke(0xFFFB8C00L, 18f, arc(Offset(250f, 260f), 120f, 20f, 160f))
            ),
            drawing(
                "subrayado", 800f, 160f,
                stroke(0xFFFFEB3BL, 70f, (0..60).map { i ->
                    val x = 60f + i * 11.5f
                    Offset(x, 80f + 14f * sin(i / 60f * 4f * PI.toFloat()))
                }, BrushType.HIGHLIGHTER)
            )
        )
    }

    private fun stroke(argb: Long, width: Float, points: List<Offset>, brush: BrushType = BrushType.PENCIL) =
        StrokeData(points, argb, width, isEraser = false, brush = brush)

    private fun poly(corners: List<Offset>): List<Offset> {
        val out = mutableListOf<Offset>()
        for (i in 1 until corners.size) {
            val a = corners[i - 1]
            val b = corners[i]
            val steps = ((b - a).getDistance() / 10f).toInt().coerceAtLeast(1)
            for (s in 0 until steps) out.add(a + (b - a) * (s / steps.toFloat()))
        }
        out.add(corners.last())
        return out
    }

    private fun star(c: Offset, r: Float): List<Offset> {
        val pts = (0..10).map { i ->
            val radius = if (i % 2 == 0) r else r * 0.42f
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            Offset(c.x + radius * cos(a), c.y + radius * sin(a))
        }
        return poly(pts)
    }

    private fun circle(c: Offset, r: Float) = (0..72).map { i ->
        val a = i / 72f * 2f * PI.toFloat()
        Offset(c.x + r * cos(a), c.y + r * sin(a))
    }

    private fun arc(c: Offset, r: Float, fromDeg: Float, toDeg: Float) = (0..30).map { i ->
        val a = (fromDeg + (toDeg - fromDeg) * i / 30f) * PI.toFloat() / 180f
        Offset(c.x + r * cos(a), c.y + r * sin(a))
    }

    /** Classic parametric heart, [s] units per step. */
    private fun heart(c: Offset, s: Float) = (0..80).map { i ->
        val t = i / 80f * 2f * PI.toFloat()
        val x = 16f * sin(t).pow(3)
        val y = 13f * cos(t) - 5f * cos(2 * t) - 2f * cos(3 * t) - cos(4 * t)
        Offset(c.x + x * s, c.y - y * s)
    }
}
