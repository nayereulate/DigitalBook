package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitalbook.notes.data.BrushType
import com.digitalbook.notes.data.StrokeData
import kotlin.math.PI
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Rendering
// ---------------------------------------------------------------------------------------------

/** Draws one stroke. [dark] shows dark ink light, for dark paper (see [inkOnPaper]). */
internal fun DrawScope.drawStrokeData(stroke: StrokeData, dark: Boolean = false) {
    val points = stroke.points
    if (points.isEmpty()) return
    val color = inkOnPaper(stroke.colorArgb, dark)
    val w = stroke.widthPx
    if (stroke.isEraser) {
        drawPath(
            smoothPath(points), color,
            style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = BlendMode.Clear
        )
        return
    }
    if (points.size == 1) {
        if (stroke.brush == BrushType.HIGHLIGHTER) {
            drawRect(color.copy(alpha = 0.32f), Offset(points[0].x - w / 4, points[0].y - w / 2), Size(w / 2, w))
        } else {
            drawCircle(color, w / 2f, points[0])
        }
        return
    }
    when (stroke.brush) {
        BrushType.PENCIL -> drawPath(
            smoothPath(points), color,
            style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        BrushType.MARKER -> drawPath(
            smoothPath(points), color.copy(alpha = 0.92f),
            style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        BrushType.HIGHLIGHTER -> drawPath(
            smoothPath(points), color.copy(alpha = 0.32f),
            style = Stroke(width = w, cap = StrokeCap.Square, join = StrokeJoin.Round)
        )
        BrushType.BRUSH -> drawBrushStroke(points, color, w)
    }
}

/** Paintbrush: slow strokes are thick, fast strokes thin, with tapered ends. */
private fun DrawScope.drawBrushStroke(points: List<Offset>, color: Color, w: Float) {
    val n = points.size
    var current = w * 0.6f
    for (i in 1 until n) {
        val d = (points[i] - points[i - 1]).getDistance()
        val target = w * (1.3f - d / (w * 8f)).coerceIn(0.45f, 1.3f)
        current = current * 0.7f + target * 0.3f
        val taper = minOf(1f, i / 5f, (n - i) / 5f).coerceAtLeast(0.3f)
        drawLine(color, points[i - 1], points[i], strokeWidth = current * taper, cap = StrokeCap.Round)
    }
}

internal fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) {
        path.lineTo(points[0].x + 0.01f, points[0].y)
        return path
    }
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val cur = points[i]
        val mid = Offset((prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
        path.quadraticTo(prev.x, prev.y, mid.x, mid.y)
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}

// ---------------------------------------------------------------------------------------------
// Icons and picker
// ---------------------------------------------------------------------------------------------

internal val BrushType.label: String
    get() = when (this) {
        BrushType.PENCIL -> "Lápiz"
        BrushType.BRUSH -> "Pincel"
        BrushType.MARKER -> "Marcador"
        BrushType.HIGHLIGHTER -> "Resaltador"
    }

private val BrushVector = iconVector(
    "brush",
    "M7,14c-1.66,0 -3,1.34 -3,3 0,1.31 -1.16,2 -2,2 0.92,1.22 2.49,2 4,2 2.21,0 4,-1.79 4,-4 0,-1.66 -1.34,-3 -3,-3zM20.71,4.63l-1.34,-1.34c-0.39,-0.39 -1.02,-0.39 -1.41,0L9,12.25 11.75,15l8.96,-8.96c0.39,-0.39 0.39,-1.02 0,-1.41z"
)

@Composable
internal fun BrushIcon(type: BrushType, tint: Color, modifier: Modifier = Modifier) {
    when (type) {
        BrushType.PENCIL -> PencilIcon(tint, modifier)
        BrushType.BRUSH -> VectorIcon(BrushVector, tint, modifier)
        BrushType.MARKER -> Canvas(modifier) {
            val s = size.minDimension
            rotate(45f) {
                drawRoundRect(tint, Offset(s * 0.36f, s * 0.04f), Size(s * 0.28f, s * 0.58f), CornerRadius(s * 0.07f))
                drawRect(tint, Offset(s * 0.40f, s * 0.64f), Size(s * 0.20f, s * 0.10f))
                drawRoundRect(tint, Offset(s * 0.43f, s * 0.75f), Size(s * 0.14f, s * 0.17f), CornerRadius(s * 0.07f))
            }
        }
        BrushType.HIGHLIGHTER -> Canvas(modifier) {
            val s = size.minDimension
            drawRect(tint.copy(alpha = 0.35f), Offset(s * 0.06f, s * 0.80f), Size(s * 0.88f, s * 0.16f))
            rotate(45f, pivot = Offset(s * 0.5f, s * 0.42f)) {
                drawRoundRect(tint, Offset(s * 0.33f, s * 0.0f), Size(s * 0.34f, s * 0.48f), CornerRadius(s * 0.06f))
                val tip = Path().apply {
                    moveTo(s * 0.36f, s * 0.50f)
                    lineTo(s * 0.64f, s * 0.50f)
                    lineTo(s * 0.60f, s * 0.70f)
                    lineTo(s * 0.44f, s * 0.78f)
                    close()
                }
                drawPath(tip, tint)
            }
        }
    }
}

/** Sheet shown when the active pen is tapped again: pick the instrument and its thickness. */
@Composable
internal fun BrushSheet(viewModel: NotebookViewModel, onPicked: () -> Unit, onLaser: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = modifier.width(340.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BrushType.entries.forEach { type ->
                    BrushOption(
                        type = type,
                        colorArgb = viewModel.pencilColorArgb,
                        baseWidth = viewModel.pencilWidthPx,
                        selected = viewModel.brush == type,
                        onClick = { viewModel.selectBrush(type); onPicked() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            PanelLabel("Grosor")
            ThicknessSlider(
                value = viewModel.pencilWidthPx,
                onValueChange = { viewModel.setPencilWidth(it) },
                valueRange = 2f..14f,
                dotColor = Color(viewModel.pencilColorArgb)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (viewModel.currentTool == com.digitalbook.notes.data.Tool.LASER) Ui.ink else Ui.chip)
                    .clickable(onClick = onLaser)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val on = viewModel.currentTool == com.digitalbook.notes.data.Tool.LASER
                LaserIcon(if (on) Ui.surface else Ui.ink, Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text("Puntero láser", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (on) Ui.surface else Ui.ink)
                    Text("Señala sin escribir: el trazo se borra solo", fontSize = 11.sp, color = if (on) Ui.surface.copy(alpha = 0.7f) else Ui.muted)
                }
            }
        }
    }
}

@Composable
private fun BrushOption(
    type: BrushType,
    colorArgb: Long,
    baseWidth: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Ui.ink else Ui.chip)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // A live sample of how this instrument writes, in the current color.
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Ui.page)
        ) {
            val pts = (0..40).map { i ->
                val t = i / 40f
                Offset(size.width * (0.12f + 0.76f * t), size.height * (0.5f + 0.28f * sin(t * 2f * PI.toFloat())))
            }
            val width = (baseWidth * type.widthScale).coerceAtMost(size.height * 0.6f)
            drawStrokeData(StrokeData(pts, colorArgb, width, isEraser = false, brush = type), Ui.dark)
        }
        BrushIcon(type, if (selected) Ui.surface else Ui.ink, Modifier.size(20.dp))
        Text(
            text = type.label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Ui.surface else Ui.ink,
            maxLines = 1,
            softWrap = false
        )
    }
}
