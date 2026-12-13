package com.digitalbook.notes.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns a hand-drawn stroke into a clean shape: a straight line, a circle/ellipse, a
 * triangle, a rectangle or another polygon. Returns null when the stroke doesn't look like
 * any of them (then it's kept as drawn).
 */
internal fun recognizeShape(raw: List<Offset>): List<Offset>? {
    if (raw.size < 4) return null
    val length = pathLength(raw)
    if (length < 30f) return null
    val start = raw.first()
    val end = raw.last()

    // Straight line: the ends are almost as far apart as the whole path is long.
    if ((end - start).getDistance() / length > 0.92f) return densify(listOf(start, end))

    val minX = raw.minOf { it.x }
    val maxX = raw.maxOf { it.x }
    val minY = raw.minOf { it.y }
    val maxY = raw.maxOf { it.y }
    val w = maxX - minX
    val h = maxY - minY
    val closed = (end - start).getDistance() < maxOf(w, h) * 0.35f
    if (!closed) {
        // Open stroke made of a few straight segments (an "L", a zigzag, an arrow…).
        val corners = simplify(raw, length * 0.035f)
        return if (corners.size in 3..5 && fitsPolyline(raw, corners, length * 0.03f)) densify(corners) else null
    }

    val center = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
    val rx = w / 2f
    val ry = h / 2f

    // Ellipse: every point sits close to the ellipse that fills the bounding box.
    if (rx > 6f && ry > 6f) {
        val err = raw.map { p ->
            val dx = (p.x - center.x) / rx
            val dy = (p.y - center.y) / ry
            abs(sqrt(dx * dx + dy * dy) - 1f)
        }.average()
        if (err < 0.11) {
            // Nearly round → a perfect circle.
            val ratio = minOf(rx, ry) / maxOf(rx, ry)
            val (ex, ey) = if (ratio > 0.86f) ((rx + ry) / 2f).let { it to it } else rx to ry
            return (0..72).map { i ->
                val a = i / 72f * 2f * PI.toFloat() - PI.toFloat() / 2f
                Offset(center.x + ex * cos(a), center.y + ey * sin(a))
            }
        }
    }

    // Polygon: find the corners of the closed path.
    val loop = raw + raw.first()
    var corners = simplify(loop, length * 0.045f).dropLast(1)
    if (corners.size < 3) return null
    corners = mergeClose(corners, maxOf(w, h) * 0.12f)
    if (corners.size !in 3..6) return null
    if (!fitsPolyline(loop, corners + corners.first(), length * 0.04f)) return null

    if (corners.size == 4 && isAxisAligned(corners)) {
        // Rectangle: square it up with the bounding box.
        return densify(listOf(Offset(minX, minY), Offset(maxX, minY), Offset(maxX, maxY), Offset(minX, maxY), Offset(minX, minY)))
    }
    return densify(corners + corners.first())
}

private fun pathLength(points: List<Offset>): Float {
    var total = 0f
    for (i in 1 until points.size) total += (points[i] - points[i - 1]).getDistance()
    return total
}

/** Ramer–Douglas–Peucker: keeps only the points that matter for the outline. */
private fun simplify(points: List<Offset>, epsilon: Float): List<Offset> {
    if (points.size < 3) return points
    var maxDist = 0f
    var index = 0
    val a = points.first()
    val b = points.last()
    for (i in 1 until points.lastIndex) {
        val d = distanceToSegment(points[i], a, b)
        if (d > maxDist) {
            maxDist = d
            index = i
        }
    }
    return if (maxDist > epsilon) {
        simplify(points.subList(0, index + 1), epsilon).dropLast(1) + simplify(points.subList(index, points.size), epsilon)
    } else {
        listOf(a, b)
    }
}

private fun mergeClose(corners: List<Offset>, minGap: Float): List<Offset> {
    val out = mutableListOf<Offset>()
    corners.forEach { c -> if (out.isEmpty() || (out.last() - c).getDistance() > minGap) out.add(c) }
    if (out.size > 2 && (out.first() - out.last()).getDistance() < minGap) out.removeAt(out.lastIndex)
    return out
}

/** True if the drawn points stay close to the simplified outline. */
private fun fitsPolyline(points: List<Offset>, poly: List<Offset>, tolerance: Float): Boolean {
    val avg = points.map { p ->
        var best = Float.MAX_VALUE
        for (i in 1 until poly.size) best = minOf(best, distanceToSegment(p, poly[i - 1], poly[i]))
        best
    }.average()
    return avg < tolerance
}

private fun isAxisAligned(corners: List<Offset>): Boolean = (corners.indices).all { i ->
    val d = corners[(i + 1) % corners.size] - corners[i]
    val angle = Math.toDegrees(kotlin.math.atan2(abs(d.y), abs(d.x)).toDouble())
    angle < 18 || angle > 72
}

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val len2 = ab.x * ab.x + ab.y * ab.y
    if (len2 == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

/** Fills straight edges with points, so every brush draws them with crisp corners. */
private fun densify(corners: List<Offset>): List<Offset> {
    val out = mutableListOf<Offset>()
    for (i in 1 until corners.size) {
        val a = corners[i - 1]
        val b = corners[i]
        val steps = ((b - a).getDistance() / 6f).toInt().coerceAtLeast(1)
        for (s in 0 until steps) out.add(a + (b - a) * (s / steps.toFloat()))
    }
    out.add(corners.last())
    return out
}
