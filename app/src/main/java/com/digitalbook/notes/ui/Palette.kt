package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

internal class PaletteSection(val title: String, val colors: List<Long>)

private val HUES = listOf(0f, 22f, 42f, 56f, 95f, 145f, 180f, 205f, 228f, 260f, 285f, 325f)

private fun hsv(h: Float, s: Float, v: Float): Long =
    android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL

/** The full range, grouped the way people think about it: pastel, light, vivid, dark, neutral. */
internal val PALETTE: List<PaletteSection> = listOf(
    PaletteSection("Pastel", HUES.map { hsv(it, 0.28f, 1f) }),
    PaletteSection("Claros", HUES.map { hsv(it, 0.55f, 0.98f) }),
    PaletteSection("Vivos", HUES.map { hsv(it, 0.90f, 0.90f) }),
    PaletteSection("Oscuros", HUES.map { hsv(it, 0.85f, 0.48f) }),
    PaletteSection(
        "Neutros",
        listOf(
            0xFF000000L, 0xFF1A1A1AL, 0xFF424242L, 0xFF616161L, 0xFF8A8A8AL, 0xFFB0B0B0L,
            0xFFD6D6D6L, 0xFFFFFFFFL, 0xFF3E2723L, 0xFF6D4C41L, 0xFFA1887FL, 0xFFD7CCC8L
        )
    )
)

@Composable
internal fun PaletteSheet(selected: Long, onPick: (Long) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = modifier.width(340.dp)
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PALETTE.forEach { section ->
                PanelLabel(section.title)
                // Two rows of six: big enough to hit with a finger.
                section.colors.chunked(6).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { argb ->
                            PaletteSwatch(
                                color = Color(argb),
                                selected = argb == selected,
                                onClick = { onPick(argb) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaletteSwatch(color: Color, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(4.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(color)
                .border(1.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
        )
        if (selected) {
            // Check mark in a color that reads on top of the swatch.
            val mark = if (color.luminance() > 0.6f) Color(0xFF1A1A1A) else Color.White
            Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                val s = size.minDimension
                val w = s * 0.16f
                drawLine(mark, Offset(s * 0.12f, s * 0.52f), Offset(s * 0.40f, s * 0.80f), w, StrokeCap.Round)
                drawLine(mark, Offset(s * 0.40f, s * 0.80f), Offset(s * 0.88f, s * 0.24f), w, StrokeCap.Round)
            }
        }
    }
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue

/** Rainbow dot that opens the full palette. */
@Composable
internal fun PaletteButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFFF5252), Color(0xFFFFD740), Color(0xFF69F0AE),
                            Color(0xFF40C4FF), Color(0xFF7C4DFF), Color(0xFFFF4081), Color(0xFFFF5252)
                        )
                    )
                )
        )
    }
}
