package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitalbook.notes.data.PageStyle

// --- Small building blocks ----------------------------------------------------------------------

@Composable
internal fun BarButton(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 42.dp,
    icon: @Composable (Color) -> Unit
) {
    val tint = when {
        selected -> Ui.surface
        enabled -> Ui.ink
        else -> Ui.disabled
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) Ui.ink else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon(tint)
    }
}

/** Color dot: the whole cell is tappable; the chosen color gets a ring. */
@Composable
internal fun BarSwatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 28.dp else 22.dp)
                .then(if (selected) Modifier.border(2.dp, color, CircleShape) else Modifier)
                .padding(if (selected) 4.dp else 0.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
internal fun BarDivider() {
    Box(
        Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(24.dp)
            .background(Ui.line)
    )
}

@Composable
internal fun PanelLabel(text: String) {
    Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ui.muted)
}

@Composable
internal fun ThicknessSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    dotColor: Color
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val previewSize = (10 + (value / valueRange.endInclusive) * 18).dp
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(previewSize.coerceAtMost(26.dp))
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = Ui.ink,
                activeTrackColor = Ui.ink,
                inactiveTrackColor = Ui.line
            )
        )
    }
}

/** Option with the icon above its label; dark when selected. */
@Composable
internal fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable (Color) -> Unit) {
    val tint = if (selected) Ui.surface else Ui.ink
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ui.ink else Ui.chip)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon(tint)
        Text(text = label, fontSize = 12.sp, color = tint, maxLines = 1, softWrap = false)
    }
}

/** Pill with text; dark when selected. */
@Composable
internal fun TextChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Ui.ink else Ui.chip)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) Ui.surface else Ui.ink,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Wide button used in dialogs. */
@Composable
internal fun DialogButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val bg = when {
        danger -> Color(0xFFD32F2F)
        primary -> Ui.ink
        else -> Ui.chip
    }
    val fg = when {
        danger -> Color.White
        primary -> Ui.surface
        else -> Ui.ink
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
internal fun CloseIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = 2.dp.toPx()
        drawLine(tint, Offset.Zero, Offset(size.width, size.height), w, StrokeCap.Round)
        drawLine(tint, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
    }
}

// --- Vector icons ---------------------------------------------------------------------------

internal fun iconVector(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { addPath(pathData = addPathNodes(it), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)) }
    }.build()

private val PencilVector = iconVector(
    "pencil",
    "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z"
)

private val FingerVector = iconVector(
    "finger",
    "M9,11.24V7.5C9,6.12 10.12,5 11.5,5S14,6.12 14,7.5v3.74c1.21,-0.81 2,-2.18 2,-3.74C16,5.01 13.99,3 11.5,3S7,5.01 7,7.5c0,1.56 0.79,2.93 2,3.74z",
    "M18.84,15.87l-4.54,-2.26c-0.17,-0.07 -0.35,-0.11 -0.54,-0.11H13v-6c0,-0.83 -0.67,-1.5 -1.5,-1.5S10,6.67 10,7.5v10.74l-3.43,-0.72c-0.08,-0.01 -0.15,-0.03 -0.24,-0.03 -0.31,0 -0.59,0.13 -0.79,0.33l-0.79,0.8 4.94,4.94c0.27,0.27 0.65,0.44 1.06,0.44h6.79c0.75,0 1.33,-0.55 1.44,-1.28l0.75,-5.27c0.01,-0.07 0.02,-0.14 0.02,-0.2 0,-0.62 -0.38,-1.16 -0.91,-1.38z"
)

private val UndoVector = iconVector(
    "undo",
    "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z"
)

private val StylusVector = iconVector(
    "stylus",
    "M17.6,2.6c0.8,-0.8 2,-0.8 2.8,0l1,1c0.8,0.8 0.8,2 0,2.8L9.2,18.6 5.4,14.8z",
    "M4.6,15.6l3.8,3.8 -5.1,1.9c-0.4,0.15 -0.8,-0.25 -0.65,-0.65z"
)

private val EraserVector = iconVector(
    "eraser",
    "M15.14,3.56l5.3,5.3c0.78,0.78 0.78,2.05 0,2.83L12.13,20H20v2H8.5l-4.94,-4.94c-0.78,-0.78 -0.78,-2.05 0,-2.83L12.31,3.56c0.78,-0.78 2.05,-0.78 2.83,0zM11.3,7.4l-6.3,6.3 4.3,4.3h0.04l6.26,-6.3z"
)

private val PhotoVector = iconVector(
    "photo",
    "M21,19V5c0,-1.1 -0.9,-2 -2,-2H5c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h14c1.1,0 2,-0.9 2,-2zM8.5,13.5l2.5,3.01L14.5,12l4.5,6H5l3.5,-4.5z"
)

private val ShareVector = iconVector(
    "share",
    "M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92 1.61,0 2.92,-1.31 2.92,-2.92s-1.31,-2.92 -2.92,-2.92z"
)

private val MoonVector = iconVector(
    "moon",
    "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z"
)

private val SunVector = iconVector(
    "sun",
    "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58zM18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06zM19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06zM7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z"
)

private val CopyVector = iconVector(
    "copy",
    "M16,1H4c-1.1,0 -2,0.9 -2,2v14h2V3h12V1zM19,5H8c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h11c1.1,0 2,-0.9 2,-2V7c0,-1.1 -0.9,-2 -2,-2zM19,21H8V7h11v14z"
)

private val BackupVector = iconVector(
    "backup",
    "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96zM14,13v4h-4v-4H7l5,-5 5,5h-3z"
)

@Composable
internal fun VectorIcon(vector: ImageVector, tint: Color, modifier: Modifier) {
    Icon(imageVector = vector, contentDescription = null, tint = tint, modifier = modifier)
}

@Composable internal fun PencilIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(PencilVector, tint, modifier)
@Composable internal fun StylusIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(StylusVector, tint, modifier)
@Composable internal fun FingerIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(FingerVector, tint, modifier)
@Composable internal fun EraserIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(EraserVector, tint, modifier)
@Composable internal fun UndoIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(UndoVector, tint, modifier)
@Composable internal fun RedoIcon(tint: Color, modifier: Modifier = Modifier) =
    VectorIcon(UndoVector, tint, modifier.graphicsLayer { scaleX = -1f })
@Composable internal fun PhotoIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(PhotoVector, tint, modifier)
@Composable internal fun ShareIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(ShareVector, tint, modifier)
@Composable internal fun MoonIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(MoonVector, tint, modifier)
@Composable internal fun SunIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(SunVector, tint, modifier)
@Composable internal fun CopyIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(CopyVector, tint, modifier)
@Composable internal fun BackupIcon(tint: Color, modifier: Modifier = Modifier) = VectorIcon(BackupVector, tint, modifier)

/** Dashed loop with a tail: the lasso. */
@Composable
internal fun LassoIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        drawOval(
            tint, Offset(s * 0.1f, s * 0.12f), Size(s * 0.8f, s * 0.56f),
            style = Stroke(s * 0.09f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(s * 0.16f, s * 0.1f)))
        )
        val tail = Path().apply {
            moveTo(s * 0.32f, s * 0.64f)
            quadraticTo(s * 0.22f, s * 0.82f, s * 0.36f, s * 0.92f)
        }
        drawPath(tail, tint, style = Stroke(s * 0.09f, cap = StrokeCap.Round))
    }
}

/** A glowing dot with a pen: the laser pointer. */
@Composable
internal fun LaserIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val dot = Offset(s * 0.28f, s * 0.72f)
        drawCircle(Color(0xFFFF3B30).copy(alpha = 0.35f), s * 0.22f, dot)
        drawCircle(Color(0xFFFF3B30), s * 0.11f, dot)
        drawLine(tint, Offset(s * 0.46f, s * 0.54f), Offset(s * 0.9f, s * 0.1f), s * 0.16f, StrokeCap.Round)
    }
}

/** Stacked pages. */
@Composable
internal fun PagesIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        drawRoundRect(tint, Offset(s * 0.3f, s * 0.08f), Size(s * 0.56f, s * 0.68f), CornerRadius(s * 0.06f), style = Stroke(s * 0.08f))
        drawRoundRect(Ui.surface, Offset(s * 0.14f, s * 0.24f), Size(s * 0.56f, s * 0.68f), CornerRadius(s * 0.06f))
        drawRoundRect(tint, Offset(s * 0.14f, s * 0.24f), Size(s * 0.56f, s * 0.68f), CornerRadius(s * 0.06f), style = Stroke(s * 0.08f))
        drawLine(tint, Offset(s * 0.26f, s * 0.44f), Offset(s * 0.58f, s * 0.44f), s * 0.06f, StrokeCap.Round)
        drawLine(tint, Offset(s * 0.26f, s * 0.6f), Offset(s * 0.58f, s * 0.6f), s * 0.06f, StrokeCap.Round)
    }
}

@Composable
internal fun TrashIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(tint, Offset(w * 0.22f, h * 0.28f), Size(w * 0.56f, h * 0.62f), CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(width = w * 0.09f))
        drawLine(tint, Offset(w * 0.12f, h * 0.24f), Offset(w * 0.88f, h * 0.24f), w * 0.09f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.40f, h * 0.10f), Offset(w * 0.60f, h * 0.10f), w * 0.09f, StrokeCap.Round)
    }
}

@Composable
internal fun PlusIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.5f, h * 0.12f), Offset(w * 0.5f, h * 0.88f), w * 0.14f, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.12f, h * 0.5f), Offset(w * 0.88f, h * 0.5f), w * 0.14f, StrokeCap.Round)
    }
}

/** Three dots in a row: "more options". */
@Composable
internal fun MenuDotsIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.10f
        for (i in -1..1) drawCircle(tint, r, center + Offset(i * size.width * 0.3f, 0f))
    }
}

/** A squiggle crossed out: "remove the whole stroke". */
@Composable
internal fun StrokeEraseIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = size.minDimension
        val squiggle = Path().apply {
            moveTo(s * 0.08f, s * 0.62f)
            cubicTo(s * 0.28f, s * 0.15f, s * 0.42f, s * 0.95f, s * 0.62f, s * 0.45f)
            cubicTo(s * 0.72f, s * 0.22f, s * 0.84f, s * 0.30f, s * 0.92f, s * 0.42f)
        }
        drawPath(squiggle, tint.copy(alpha = 0.55f), style = Stroke(width = s * 0.09f, cap = StrokeCap.Round))
        drawLine(tint, Offset(s * 0.18f, s * 0.18f), Offset(s * 0.82f, s * 0.82f), s * 0.11f, StrokeCap.Round)
        drawLine(tint, Offset(s * 0.82f, s * 0.18f), Offset(s * 0.18f, s * 0.82f), s * 0.11f, StrokeCap.Round)
    }
}

/** Ruler glyph; longer for bigger rulers. */
@Composable
internal fun RulerIcon(tint: Color, size: RulerSize, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = this.size.minDimension
        val len = s * when (size) { RulerSize.SMALL -> 0.55f; RulerSize.MEDIUM -> 0.75f; RulerSize.LARGE -> 0.95f }
        val left = (s - len) / 2f
        drawRoundRect(tint, Offset(left, s * 0.32f), Size(len, s * 0.36f), CornerRadius(s * 0.05f), style = Stroke(s * 0.07f))
        var x = left + s * 0.1f
        var i = 0
        while (x < left + len - s * 0.05f) {
            drawLine(tint, Offset(x, s * 0.32f), Offset(x, s * (if (i % 2 == 0) 0.50f else 0.43f)), s * 0.06f)
            x += s * 0.1f
            i++
        }
    }
}

@Composable
internal fun CompassIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val top = Offset(s * 0.5f, s * 0.12f)
        drawCircle(tint, s * 0.08f, top)
        drawLine(tint, top, Offset(s * 0.24f, s * 0.88f), s * 0.09f, StrokeCap.Round)
        drawLine(tint, top, Offset(s * 0.76f, s * 0.88f), s * 0.09f, StrokeCap.Round)
        drawLine(tint, Offset(s * 0.36f, s * 0.55f), Offset(s * 0.64f, s * 0.55f), s * 0.06f, StrokeCap.Round)
    }
}

/** Miniature of a paper style. */
@Composable
internal fun PageStyleIcon(style: PageStyle, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val l = w * 0.1f
        val t = h * 0.1f
        val r = w * 0.9f
        val b = h * 0.9f
        drawRoundRect(tint, Offset(l, t), Size(r - l, b - t), CornerRadius(w * 0.08f), style = Stroke(width = w * 0.07f))
        val thin = w * 0.04f
        when (style) {
            PageStyle.BLANK -> Unit
            PageStyle.LINES -> for (i in 1..2) {
                val y = t + (b - t) * (i / 3f)
                drawLine(tint, Offset(w * 0.22f, y), Offset(w * 0.78f, y), w * 0.05f)
            }
            PageStyle.GRID -> for (i in 1..2) {
                val y = t + (b - t) * (i / 3f)
                val x = l + (r - l) * (i / 3f)
                drawLine(tint, Offset(w * 0.14f, y), Offset(w * 0.86f, y), w * 0.045f)
                drawLine(tint, Offset(x, h * 0.14f), Offset(x, h * 0.86f), w * 0.045f)
            }
            PageStyle.DOTS -> for (iy in 0..2) for (ix in 0..2) {
                drawCircle(tint, w * 0.05f, Offset(w * 0.28f + ix * w * 0.22f, h * 0.28f + iy * h * 0.22f))
            }
            PageStyle.MILLIMETER -> for (i in 1..7) {
                val f = i / 8f
                val strong = i == 4
                drawLine(tint.copy(alpha = if (strong) 1f else 0.45f), Offset(l + (r - l) * f, t), Offset(l + (r - l) * f, b), if (strong) thin * 1.4f else thin * 0.7f)
                drawLine(tint.copy(alpha = if (strong) 1f else 0.45f), Offset(l, t + (b - t) * f), Offset(r, t + (b - t) * f), if (strong) thin * 1.4f else thin * 0.7f)
            }
            PageStyle.STAFF -> for (g in 0..1) for (k in 0..4) {
                val y = h * (0.22f + g * 0.36f) + k * h * 0.055f
                drawLine(tint, Offset(w * 0.18f, y), Offset(w * 0.82f, y), thin)
            }
            PageStyle.CORNELL -> {
                drawLine(tint, Offset(l, h * 0.3f), Offset(r, h * 0.3f), thin * 1.5f)
                drawLine(tint, Offset(l, h * 0.72f), Offset(r, h * 0.72f), thin * 1.5f)
                drawLine(tint, Offset(w * 0.36f, h * 0.3f), Offset(w * 0.36f, h * 0.72f), thin * 1.5f)
            }
            PageStyle.CALLIGRAPHY -> for (g in 0..1) {
                val base = h * (0.42f + g * 0.32f)
                drawLine(tint, Offset(w * 0.18f, base), Offset(w * 0.82f, base), thin * 1.4f)
                drawLine(
                    tint.copy(alpha = 0.6f), Offset(w * 0.18f, base - h * 0.1f), Offset(w * 0.82f, base - h * 0.1f), thin,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.06f, w * 0.05f))
                )
            }
        }
    }
}
