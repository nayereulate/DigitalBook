package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Ruler lengths in real centimeters. */
enum class RulerSize(val cm: Int, val label: String) {
    SMALL(5, "Pequeña"), MEDIUM(10, "Mediana"), LARGE(15, "Grande")
}

/** Physical pixels per centimeter of this screen, so the ruler measures for real. */
@Composable
internal fun rememberPxPerCm(): Float {
    val metrics = LocalContext.current.resources.displayMetrics
    return remember(metrics) {
        val dpi = if (metrics.xdpi in 100f..1000f) metrics.xdpi else metrics.densityDpi.toFloat()
        dpi / 2.54f
    }
}

internal fun rulerLengthPx(size: RulerSize, pxPerCm: Float) = (size.cm + 1.2f) * pxPerCm
internal fun rulerThicknessPx(pxPerCm: Float) = 1.3f * pxPerCm
private fun rulerMarginPx(pxPerCm: Float) = 0.6f * pxPerCm

private fun dirOf(angleDeg: Float): Offset {
    val a = angleDeg * PI.toFloat() / 180f
    return Offset(cos(a), sin(a))
}

private fun Offset.dot(o: Offset) = x * o.x + y * o.y

/** An edge of the ruler that a stroke is following. */
internal class SnapLine(private val origin: Offset, private val dir: Offset, private val halfLen: Float) {
    fun project(p: Offset): Offset = origin + dir * (p - origin).dot(dir).coerceIn(-halfLen, halfLen)
}

/**
 * If [p] starts just outside one of the ruler's long edges, returns that edge so the stroke
 * can be drawn perfectly straight along it.
 */
internal fun rulerSnapLine(
    p: Offset,
    center: Offset,
    angleDeg: Float,
    size: RulerSize,
    pxPerCm: Float,
    snapPx: Float
): SnapLine? {
    val dir = dirOf(angleDeg)
    val normal = Offset(-dir.y, dir.x)
    val rel = p - center
    val len = rulerLengthPx(size, pxPerCm)
    val half = rulerThicknessPx(pxPerCm) / 2f
    if (abs(rel.dot(dir)) > len / 2f + snapPx) return null
    val across = rel.dot(normal)
    if (abs(across) < half - 2f || abs(across) > half + snapPx) return null
    val side = if (across > 0) 1f else -1f
    return SnapLine(center + normal * (side * half), dir, len / 2f)
}

private enum class Grab { NONE, RULER, RULER_CLOSE, COMPASS_CENTER, COMPASS_KNOB, COMPASS_TIP, COMPASS_CLOSE }

/**
 * Ruler and compass layer. Touches that land on a tool move/rotate/use it; anything else
 * falls through to the page so you can keep writing.
 *
 * Ruler: drag with one finger to move, twist with two to rotate (snaps to 0°, 45°, 90°…).
 * Compass: drag the center pin to move it, the white knob to open/close it, and the colored
 * tip around the center to draw the arc or circle.
 */
@Composable
internal fun GeometryOverlay(
    viewModel: NotebookViewModel,
    pxPerCm: Float,
    inkArgb: Long,
    onArc: (List<Offset>) -> Unit,
    onArcEnd: (List<Offset>) -> Unit,
    modifier: Modifier = Modifier
) {
    val rulerSize = viewModel.rulerSize
    if (rulerSize == null && !viewModel.compassVisible) return
    val density = LocalDensity.current
    val dp = density.density
    val textPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(pxPerCm) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val grab = hitTest(viewModel, down.position, pxPerCm, dp)
                    if (grab == Grab.NONE) return@awaitEachGesture
                    down.consume()

                    // Compass arc state
                    val arc = mutableListOf<Offset>()
                    var arcAngle = viewModel.compassAngle * PI.toFloat() / 180f
                    if (grab == Grab.COMPASS_TIP) {
                        arc += viewModel.compassCenter + Offset(cos(arcAngle), sin(arcAngle)) * viewModel.compassRadius
                    }
                    // Ruler rotation state
                    var rawAngle = viewModel.rulerAngle
                    var lastTwist: Float? = null

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            val up = event.changes.firstOrNull()?.position ?: down.position
                            if ((up - down.position).getDistance() < 24 * dp) {
                                if (grab == Grab.RULER_CLOSE) viewModel.showRuler(null, Offset.Zero)
                                if (grab == Grab.COMPASS_CLOSE) viewModel.showCompass(false, Offset.Zero)
                            }
                            event.changes.forEach { it.consume() }
                            break
                        }
                        val primary = pressed.first()
                        when (grab) {
                            Grab.RULER -> {
                                val pan = pressed.fold(Offset.Zero) { acc, c -> acc + c.positionChange() } / pressed.size.toFloat()
                                viewModel.rulerCenter += pan
                                if (pressed.size >= 2) {
                                    val v = pressed[1].position - pressed[0].position
                                    val twist = atan2(v.y, v.x) * 180f / PI.toFloat()
                                    lastTwist?.let { prev ->
                                        var d = twist - prev
                                        if (d > 180f) d -= 360f
                                        if (d < -180f) d += 360f
                                        rawAngle += d
                                        viewModel.rulerAngle = snapAngle(rawAngle)
                                    }
                                    lastTwist = twist
                                } else {
                                    lastTwist = null
                                }
                            }
                            Grab.COMPASS_CENTER -> viewModel.compassCenter += primary.positionChange()
                            Grab.COMPASS_KNOB -> {
                                val dir = dirOf(viewModel.compassAngle)
                                viewModel.compassRadius =
                                    (viewModel.compassRadius + primary.positionChange().dot(dir)).coerceAtLeast(80 * dp)
                            }
                            Grab.COMPASS_TIP -> {
                                val c = viewModel.compassCenter
                                val r = viewModel.compassRadius
                                val f = primary.position - c
                                val target = atan2(f.y, f.x)
                                var d = target - arcAngle
                                while (d > PI) d -= (2 * PI).toFloat()
                                while (d < -PI) d += (2 * PI).toFloat()
                                val steps = ceil(abs(d) / (2f * PI.toFloat() / 180f)).toInt().coerceAtLeast(1)
                                for (s in 1..steps) {
                                    val a = arcAngle + d * s / steps
                                    arc += c + Offset(cos(a), sin(a)) * r
                                }
                                arcAngle += d
                                viewModel.compassAngle = arcAngle * 180f / PI.toFloat()
                                onArc(arc.toList())
                            }
                            else -> Unit
                        }
                        event.changes.forEach { it.consume() }
                    }
                    if (grab == Grab.COMPASS_TIP && arc.size > 1) onArcEnd(arc.toList())
                }
            }
    ) {
        rulerSize?.let { drawRuler(viewModel, it, pxPerCm, textPaint) }
        if (viewModel.compassVisible) drawCompass(viewModel, pxPerCm, Color(inkArgb), textPaint)
    }
}

/** Snaps to the nearest multiple of 45° when within 3°. */
private fun snapAngle(raw: Float): Float {
    val nearest = (raw / 45f).roundToInt() * 45f
    return if (abs(raw - nearest) < 3f) nearest else raw
}

private fun hitTest(vm: NotebookViewModel, p: Offset, pxPerCm: Float, dp: Float): Grab {
    if (vm.compassVisible) {
        val c = vm.compassCenter
        val dir = dirOf(vm.compassAngle)
        val r = vm.compassRadius
        if ((p - (c - dir * (44 * dp))).getDistance() < 22 * dp) return Grab.COMPASS_CLOSE
        if ((p - (c + dir * r)).getDistance() < 32 * dp) return Grab.COMPASS_TIP
        if ((p - (c + dir * (r - 52 * dp))).getDistance() < 24 * dp) return Grab.COMPASS_KNOB
        if ((p - c).getDistance() < 28 * dp) return Grab.COMPASS_CENTER
    }
    val size = vm.rulerSize ?: return Grab.NONE
    val dir = dirOf(vm.rulerAngle)
    val normal = Offset(-dir.y, dir.x)
    val rel = p - vm.rulerCenter
    val len = rulerLengthPx(size, pxPerCm)
    val closeAt = vm.rulerCenter + dir * (len / 2f - 20 * dp)
    if ((p - closeAt).getDistance() < 20 * dp) return Grab.RULER_CLOSE
    if (abs(rel.dot(dir)) <= len / 2f && abs(rel.dot(normal)) <= rulerThicknessPx(pxPerCm) / 2f) return Grab.RULER
    return Grab.NONE
}

private fun DrawScope.drawRuler(vm: NotebookViewModel, size: RulerSize, pxPerCm: Float, paint: android.graphics.Paint) {
    val c = vm.rulerCenter
    val len = rulerLengthPx(size, pxPerCm)
    val thick = rulerThicknessPx(pxPerCm)
    val left = c.x - len / 2f
    val top = c.y - thick / 2f
    val margin = rulerMarginPx(pxPerCm)
    val tick = Color(0xFF5A5A5A)
    rotate(vm.rulerAngle, pivot = c) {
        drawRoundRect(Color(0x1F000000), Offset(left + 2.dp.toPx(), top + 3.dp.toPx()), Size(len, thick), CornerRadius(6.dp.toPx()))
        drawRoundRect(Color(0xE6FBFAF5), Offset(left, top), Size(len, thick), CornerRadius(6.dp.toPx()))
        drawRoundRect(Color(0x33000000), Offset(left, top), Size(len, thick), CornerRadius(6.dp.toPx()), style = Stroke(1.dp.toPx()))

        // Millimeter ticks on both long edges, numbers along the top.
        val mm = size.cm * 10
        for (i in 0..mm) {
            val x = left + margin + i * pxPerCm / 10f
            val l = when {
                i % 10 == 0 -> thick * 0.30f
                i % 5 == 0 -> thick * 0.20f
                else -> thick * 0.12f
            }
            val w = if (i % 10 == 0) 1.4.dp.toPx() else 0.9.dp.toPx()
            drawLine(tick, Offset(x, top), Offset(x, top + l), w)
            drawLine(tick, Offset(x, top + thick), Offset(x, top + thick - l), w)
        }
        paint.color = 0xFF5A5A5A.toInt()
        paint.textSize = 11.sp.toPx()
        paint.isFakeBoldText = false
        drawIntoCanvas { canvas ->
            for (cm in 0..size.cm) {
                canvas.nativeCanvas.drawText(
                    cm.toString(), left + margin + cm * pxPerCm, top + thick * 0.30f + paint.textSize + 1.dp.toPx(), paint
                )
            }
            // Current angle in the middle, so straight lines at exact angles are easy.
            val shown = ((vm.rulerAngle % 360f + 360f) % 360f).roundToInt()
            paint.textSize = 13.sp.toPx()
            paint.isFakeBoldText = true
            paint.color = 0xFF1A1A1A.toInt()
            canvas.nativeCanvas.drawText("$shown°", c.x, top + thick * 0.78f, paint)
        }

        // Close button at the right end.
        val closeC = Offset(left + len - 20.dp.toPx(), c.y)
        drawCircle(Color(0xFFEDEDED), 11.dp.toPx(), closeC)
        drawCross(closeC, 4.dp.toPx(), Color(0xFF5A5A5A))
    }
}

private fun DrawScope.drawCompass(vm: NotebookViewModel, pxPerCm: Float, ink: Color, paint: android.graphics.Paint) {
    val c = vm.compassCenter
    val r = vm.compassRadius
    val dir = dirOf(vm.compassAngle)
    val normal = Offset(-dir.y, dir.x)
    val tip = c + dir * r
    val knob = c + dir * (r - 52.dp.toPx())
    val closeC = c - dir * 44.dp.toPx()
    val metal = Color(0xFF455A64)

    // Where the circle will go.
    drawCircle(
        ink.copy(alpha = 0.35f), r, c,
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
    )
    drawLine(metal, c, tip, 5.dp.toPx(), StrokeCap.Round)

    // Center pin
    drawCircle(Color(0x22000000), 22.dp.toPx(), c)
    drawCircle(Color(0xFF263238), 9.dp.toPx(), c)
    drawCircle(Color.White, 3.5.dp.toPx(), c)

    // Opening knob with arrows along the arm
    drawCircle(Color.White, 14.dp.toPx(), knob)
    drawCircle(metal, 14.dp.toPx(), knob, style = Stroke(2.dp.toPx()))
    val a = 6.dp.toPx()
    drawLine(metal, knob - dir * a, knob + dir * a, 2.dp.toPx(), StrokeCap.Round)
    drawLine(metal, knob + dir * a, knob + dir * (a * 0.4f) + normal * (a * 0.5f), 2.dp.toPx(), StrokeCap.Round)
    drawLine(metal, knob + dir * a, knob + dir * (a * 0.4f) - normal * (a * 0.5f), 2.dp.toPx(), StrokeCap.Round)
    drawLine(metal, knob - dir * a, knob - dir * (a * 0.4f) + normal * (a * 0.5f), 2.dp.toPx(), StrokeCap.Round)
    drawLine(metal, knob - dir * a, knob - dir * (a * 0.4f) - normal * (a * 0.5f), 2.dp.toPx(), StrokeCap.Round)

    // Drawing tip in the ink color
    drawCircle(Color(0x33000000), 21.dp.toPx(), tip)
    drawCircle(ink, 18.dp.toPx(), tip)
    drawCircle(Color.White, 18.dp.toPx(), tip, style = Stroke(3.dp.toPx()))

    // Close button, on the opposite side of the arm
    drawCircle(Color(0xFFEDEDED), 12.dp.toPx(), closeC)
    drawCross(closeC, 4.dp.toPx(), Color(0xFF5A5A5A))

    // Radius readout
    paint.color = 0xFF1A1A1A.toInt()
    paint.textSize = 13.sp.toPx()
    paint.isFakeBoldText = true
    val label = c + dir * (r / 2f) + normal * 20.dp.toPx()
    drawIntoCanvas {
        it.nativeCanvas.drawText(String.format("%.1f cm", r / pxPerCm), label.x, label.y + paint.textSize / 3f, paint)
    }
}

private fun DrawScope.drawCross(center: Offset, half: Float, color: Color) {
    drawLine(color, center + Offset(-half, -half), center + Offset(half, half), 1.8.dp.toPx(), StrokeCap.Round)
    drawLine(color, center + Offset(half, -half), center + Offset(-half, half), 1.8.dp.toPx(), StrokeCap.Round)
}
