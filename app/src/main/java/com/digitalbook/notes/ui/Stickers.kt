package com.digitalbook.notes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.digitalbook.notes.data.PlacedNote
import com.digitalbook.notes.data.Sticker
import com.digitalbook.notes.data.StickerKind
import com.digitalbook.notes.data.StrokeData

/** Classic sticky-note paper colors. */
internal val NOTE_COLORS = listOf(
    0xFFFFF59DL, 0xFFFFCC80L, 0xFFF8BBD0L, 0xFFB3E5FCL,
    0xFFC8E6C9L, 0xFFD1C4E9L, 0xFFB2DFDBL, 0xFFFFFFFFL
)

/** Width of a sticker box in units: the editor canvas maps its full width to this. */
private const val UNITS = 1000f

private val INK: Color get() = Ui.ink

// ---------------------------------------------------------------------------------------------
// Rendering
// ---------------------------------------------------------------------------------------------

/**
 * Draws sticker content into the rect at [left],[top], [width] px wide. With [noteArgb] it is
 * a sticky note: paper with a soft shadow and a slightly darker glue strip.
 */
internal fun DrawScope.drawSticker(
    strokes: List<StrokeData>,
    boxW: Float,
    boxH: Float,
    noteArgb: Long?,
    left: Float,
    top: Float,
    width: Float
) {
    val scale = width / boxW
    val height = boxH * scale
    if (noteArgb != null) {
        drawRect(Color.Black.copy(alpha = 0.10f), Offset(left + 2.dp.toPx(), top + 4.dp.toPx()), Size(width, height))
        drawRect(Color(noteArgb), Offset(left, top), Size(width, height))
        drawRect(Color.Black.copy(alpha = 0.05f), Offset(left, top), Size(width, height * 0.12f))
    }
    clipRect(left, top, left + width, top + height) {
        withTransform({
            translate(left, top)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            // Ink on a note stays as written (the note is light paper); bare drawings follow the theme.
            strokes.forEach { drawStrokeData(it, dark = noteArgb == null && Ui.dark) }
        }
    }
}

internal fun DrawScope.drawPlacedNote(note: PlacedNote) =
    drawSticker(note.strokes, note.boxW, note.boxH, note.noteArgb, note.left, note.top, note.width)

/** Fits a sticker centered inside this canvas, for thumbnails. */
private fun DrawScope.drawStickerThumb(sticker: Sticker) {
    val pad = size.minDimension * 0.12f
    val scale = minOf((size.width - 2 * pad) / sticker.boxW, (size.height - 2 * pad) / sticker.boxH)
    val w = sticker.boxW * scale
    val h = sticker.boxH * scale
    drawSticker(
        sticker.strokes, sticker.boxW, sticker.boxH,
        if (sticker.kind == StickerKind.NOTE) sticker.noteArgb else null,
        (size.width - w) / 2f, (size.height - h) / 2f, w
    )
}

// ---------------------------------------------------------------------------------------------
// Sticker sheet: browse, create, place, delete
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StickerSheet(
    viewModel: NotebookViewModel,
    onCreate: (StickerKind) -> Unit,
    onPick: (Sticker) -> Unit,
    modifier: Modifier = Modifier
) {
    var kind by remember { mutableStateOf(StickerKind.NOTE) }
    var armedDelete by remember { mutableStateOf<String?>(null) }

    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = modifier
            .width(340.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Stickers", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = INK)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip(
                    label = "Notas",
                    selected = kind == StickerKind.NOTE,
                    onClick = { kind = StickerKind.NOTE; armedDelete = null },
                    modifier = Modifier.weight(1f)
                ) { tint -> StickyNoteIcon(tint, Modifier.size(22.dp)) }
                OptionChip(
                    label = "Dibujos",
                    selected = kind == StickerKind.DRAWING,
                    onClick = { kind = StickerKind.DRAWING; armedDelete = null },
                    modifier = Modifier.weight(1f)
                ) { tint -> BrushIcon(com.digitalbook.notes.data.BrushType.BRUSH, tint, Modifier.size(22.dp)) }
            }

            val items = viewModel.stickers.filter { it.kind == kind }
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val cells: List<Sticker?> = listOf(null) + items
                cells.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { sticker ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Ui.chip)
                                    .then(
                                        if (sticker == null) Modifier.clickable { onCreate(kind) }
                                        else Modifier.combinedClickable(
                                            onClick = {
                                                if (armedDelete == sticker.id) {
                                                    viewModel.deleteSticker(sticker.id)
                                                    armedDelete = null
                                                } else {
                                                    onPick(sticker)
                                                }
                                            },
                                            onLongClick = { armedDelete = sticker.id }
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (sticker == null) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        PlusIcon(INK, Modifier.size(18.dp))
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            if (kind == StickerKind.NOTE) "Nueva nota" else "Nuevo dibujo",
                                            fontSize = 11.sp, fontWeight = FontWeight.Medium, color = INK
                                        )
                                    }
                                } else {
                                    Canvas(Modifier.fillMaxSize()) { drawStickerThumb(sticker) }
                                    if (armedDelete == sticker.id) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(Color(0xE6D32F2F)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Eliminar", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Text(
                if (items.isEmpty()) "Crea uno y quedará guardado para usarlo en cualquier página."
                else "Toca para pegar · mantén presionado para eliminar",
                fontSize = 12.sp, color = Ui.muted
            )
        }
    }
}

@Composable
internal fun StickyNoteIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(s * 0.14f, s * 0.14f)
            lineTo(s * 0.86f, s * 0.14f)
            lineTo(s * 0.86f, s * 0.62f)
            lineTo(s * 0.62f, s * 0.86f)
            lineTo(s * 0.14f, s * 0.86f)
            close()
        }
        drawPath(path, tint, style = Stroke(s * 0.08f))
        drawLine(tint, Offset(s * 0.62f, s * 0.86f), Offset(s * 0.62f, s * 0.62f), s * 0.08f)
        drawLine(tint, Offset(s * 0.62f, s * 0.62f), Offset(s * 0.86f, s * 0.62f), s * 0.08f)
        drawLine(tint, Offset(s * 0.28f, s * 0.36f), Offset(s * 0.72f, s * 0.36f), s * 0.07f, StrokeCap.Round)
        drawLine(tint, Offset(s * 0.28f, s * 0.52f), Offset(s * 0.52f, s * 0.52f), s * 0.07f, StrokeCap.Round)
    }
}

// ---------------------------------------------------------------------------------------------
// Editor: draw a new sticker
// ---------------------------------------------------------------------------------------------

@Composable
internal fun StickerEditor(
    kind: StickerKind,
    viewModel: NotebookViewModel,
    onSaved: (Sticker) -> Unit,
    onClose: () -> Unit
) {
    val strokes = remember { mutableStateListOf<StrokeData>() }
    var pending by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var noteArgb by remember { mutableStateOf(NOTE_COLORS.first()) }
    var canvasPx by remember { mutableStateOf(1f) }
    var showPalette by remember { mutableStateOf(false) }

    fun currentStroke(points: List<Offset>) = StrokeData(
        points = points,
        colorArgb = viewModel.pencilColorArgb,
        widthPx = viewModel.pencilWidthPx * viewModel.brush.widthScale,
        isEraser = false,
        brush = viewModel.brush
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Ui.backdrop)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(16.dp)) {
                        drawLine(INK, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                        drawLine(INK, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                Text(
                    if (kind == StickerKind.NOTE) "Nueva nota" else "Nuevo dibujo",
                    fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = INK,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
                val canSave = strokes.isNotEmpty()
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (canSave) INK else Ui.disabled)
                        .clickable(enabled = canSave) {
                            onSaved(save(kind, noteArgb, strokes, canvasPx, viewModel))
                        }
                        .padding(horizontal = 20.dp, vertical = 11.dp)
                ) {
                    Text("Guardar", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ui.surface)
                }
            }

            // Canvas
            Box(
                Modifier
                    .fillMaxWidth(0.9f)
                    .aspectRatio(1f)
                    .shadow(if (kind == StickerKind.NOTE) 6.dp else 2.dp, RoundedCornerShape(if (kind == StickerKind.NOTE) 2.dp else 16.dp))
                    .clip(RoundedCornerShape(if (kind == StickerKind.NOTE) 2.dp else 16.dp))
                    .background(if (kind == StickerKind.NOTE) Color(noteArgb) else Ui.page)
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val points = mutableListOf(down.position)
                                pending = points.toList()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break
                                    points.add(change.position)
                                    pending = points.toList()
                                    change.consume()
                                }
                                strokes.add(currentStroke(points))
                                pending = emptyList()
                            }
                        }
                ) {
                    canvasPx = size.width
                    if (kind == StickerKind.DRAWING) drawChecker()
                    if (kind == StickerKind.NOTE) {
                        drawRect(Color.Black.copy(alpha = 0.05f), Offset.Zero, Size(size.width, size.height * 0.12f))
                    }
                    val inkDark = kind == StickerKind.DRAWING && Ui.dark
                    strokes.forEach { drawStrokeData(it, inkDark) }
                    if (pending.isNotEmpty()) drawStrokeData(currentStroke(pending), inkDark)
                }
            }

            if (kind == StickerKind.NOTE) {
                PanelLabel("Color de la nota")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NOTE_COLORS.forEach { argb ->
                        val selected = argb == noteArgb
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(if (selected) Modifier.border(2.5.dp, INK, RoundedCornerShape(6.dp)) else Modifier.border(1.dp, Color(0x22000000), RoundedCornerShape(6.dp)))
                                .padding(if (selected) 4.dp else 0.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(argb))
                                .clickable { noteArgb = argb }
                        )
                    }
                }
            }

            PanelLabel("Tinta")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                viewModel.recentColors.take(6).forEach { argb ->
                    BarSwatch(
                        color = if (kind == StickerKind.DRAWING) inkOnPaper(argb, Ui.dark) else Color(argb),
                        selected = viewModel.pencilColorArgb == argb,
                        onClick = { viewModel.setPencilColor(argb) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    PaletteButton(onClick = { showPalette = true })
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Ui.surface)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.digitalbook.notes.data.BrushType.entries.forEach { type ->
                    BarButton(selected = viewModel.brush == type, onClick = { viewModel.selectBrush(type) }) { tint ->
                        BrushIcon(type, tint, Modifier.size(22.dp))
                    }
                }
                Box(Modifier.width(1.dp).height(26.dp).background(Color(0xFFE4E4E4)))
                BarButton(selected = false, enabled = strokes.isNotEmpty(), onClick = { strokes.removeAt(strokes.lastIndex) }) { tint ->
                    UndoIcon(tint, Modifier.size(22.dp))
                }
                BarButton(selected = false, enabled = strokes.isNotEmpty(), onClick = { strokes.clear() }) { tint ->
                    TrashIcon(tint, Modifier.size(22.dp))
                }
            }
        }

        if (showPalette) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.2f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showPalette = false },
                contentAlignment = Alignment.Center
            ) {
                PaletteSheet(
                    selected = viewModel.pencilColorArgb,
                    onPick = { viewModel.setPencilColor(it); showPalette = false },
                    modifier = Modifier
                        .padding(12.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                )
            }
        }
    }
}

/** Light checkerboard: shows that a drawing sticker has no background. */
private fun DrawScope.drawChecker() {
    val cell = 14.dp.toPx()
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < size.width) {
            drawRect(Ui.chip, Offset(x, y), Size(cell, cell))
            x += cell * 2
        }
        y += cell
        row++
    }
}

/** Converts editor pixels to sticker units; drawings are cropped to their ink. */
private fun save(
    kind: StickerKind,
    noteArgb: Long,
    strokes: List<StrokeData>,
    canvasPx: Float,
    viewModel: NotebookViewModel
): Sticker {
    val k = UNITS / canvasPx
    var scaled = strokes.map { s -> s.copy(points = s.points.map { it * k }, widthPx = s.widthPx * k) }
    var boxW = UNITS
    var boxH = UNITS
    if (kind == StickerKind.DRAWING) {
        val pad = (scaled.maxOf { it.widthPx } / 2f) + 20f
        val minX = scaled.minOf { s -> s.points.minOf { it.x } } - pad
        val minY = scaled.minOf { s -> s.points.minOf { it.y } } - pad
        val maxX = scaled.maxOf { s -> s.points.maxOf { it.x } } + pad
        val maxY = scaled.maxOf { s -> s.points.maxOf { it.y } } + pad
        val origin = Offset(minX, minY)
        scaled = scaled.map { s -> s.copy(points = s.points.map { it - origin }) }
        boxW = (maxX - minX).coerceAtLeast(1f)
        boxH = (maxY - minY).coerceAtLeast(1f)
    }
    return viewModel.saveSticker(kind, noteArgb, scaled, boxW, boxH)
}

// ---------------------------------------------------------------------------------------------
// Placement: move and resize the sticker, then stick it on the page
// ---------------------------------------------------------------------------------------------

private enum class PlaceGrab { NONE, MOVE, RESIZE }

@Composable
internal fun PlacementOverlay(
    item: Placement,
    onCancel: () -> Unit,
    onConfirm: (left: Float, top: Float, width: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val key = when (item) {
        is Placement.StickerItem -> item.sticker.id
        is Placement.ImageItem -> item.fileName
    }
    val aspect = item.aspect
    BoxWithConstraints(modifier.fillMaxSize()) {
        val areaW = with(density) { maxWidth.toPx() }
        val areaH = with(density) { maxHeight.toPx() }
        val minW = with(density) { 48.dp.toPx() }
        val handleR = with(density) { 16.dp.toPx() }
        val initialW = when (item) {
            is Placement.ImageItem -> minOf(areaW * 0.7f, areaH * 0.5f / aspect)
            is Placement.StickerItem -> if (item.sticker.kind == StickerKind.NOTE) {
                with(density) { 180.dp.toPx() }
            } else {
                (item.sticker.boxW * with(density) { 300.dp.toPx() } / UNITS).coerceIn(minW, areaW * 0.9f)
            }
        }
        var width by remember(key) { mutableStateOf(initialW) }
        var left by remember(key) { mutableStateOf((areaW - initialW) / 2f) }
        var top by remember(key) { mutableStateOf(areaH * 0.42f - initialW * aspect / 2f) }
        val height = width * aspect

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(key) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val h = width * aspect
                        val corner = Offset(left + width, top + h)
                        val grab = when {
                            (down.position - corner).getDistance() < handleR * 2.2f -> PlaceGrab.RESIZE
                            down.position.x in left..(left + width) && down.position.y in top..(top + h) -> PlaceGrab.MOVE
                            else -> PlaceGrab.NONE
                        }
                        var lastSpan: Float? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                // Pinch to resize around the center, drag to move.
                                val span = (pressed[0].position - pressed[1].position).getDistance()
                                lastSpan?.let { prev ->
                                    if (prev > 0f) {
                                        val cx = left + width / 2f
                                        val cy = top + width * aspect / 2f
                                        width = (width * span / prev).coerceIn(minW, areaW * 1.5f)
                                        left = cx - width / 2f
                                        top = cy - width * aspect / 2f
                                    }
                                }
                                lastSpan = span
                                val pan = pressed.fold(Offset.Zero) { acc, c -> acc + c.positionChange() } / pressed.size.toFloat()
                                left += pan.x
                                top += pan.y
                            } else {
                                lastSpan = null
                                val d = pressed[0].positionChange()
                                when (grab) {
                                    PlaceGrab.MOVE -> { left += d.x; top += d.y }
                                    PlaceGrab.RESIZE -> width = (width + d.x).coerceIn(minW, areaW * 1.5f)
                                    PlaceGrab.NONE -> Unit
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            drawRect(Color.Black.copy(alpha = 0.06f))
            when (item) {
                is Placement.StickerItem -> {
                    val sticker = item.sticker
                    drawSticker(
                        sticker.strokes, sticker.boxW, sticker.boxH,
                        if (sticker.kind == StickerKind.NOTE) sticker.noteArgb else null,
                        left, top, width
                    )
                }
                is Placement.ImageItem -> {
                    val bitmap = com.digitalbook.notes.data.ImageStore.bitmap(item.fileName)
                    if (bitmap != null) {
                        drawImage(
                            bitmap,
                            dstOffset = androidx.compose.ui.unit.IntOffset(left.toInt(), top.toInt()),
                            dstSize = androidx.compose.ui.unit.IntSize(width.toInt().coerceAtLeast(1), height.toInt().coerceAtLeast(1))
                        )
                    }
                }
            }
            val pad = 6.dp.toPx()
            drawRect(
                Color(0xFF1A73E8), Offset(left - pad, top - pad), Size(width + 2 * pad, height + 2 * pad),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f)))
            )
            val corner = Offset(left + width, top + height)
            drawCircle(Color.White, handleR, corner)
            drawCircle(Color(0xFF1A73E8), handleR, corner, style = Stroke(2.5.dp.toPx()))
            val a = handleR * 0.45f
            val blue = Color(0xFF1A73E8)
            val sw = 2.dp.toPx()
            val h = a * 0.55f
            drawLine(blue, corner - Offset(a, a), corner + Offset(a, a), sw, StrokeCap.Round)
            // Arrowheads at both ends of the diagonal.
            drawLine(blue, corner + Offset(a, a), corner + Offset(a - h, a), sw, StrokeCap.Round)
            drawLine(blue, corner + Offset(a, a), corner + Offset(a, a - h), sw, StrokeCap.Round)
            drawLine(blue, corner - Offset(a, a), corner - Offset(a - h, a), sw, StrokeCap.Round)
            drawLine(blue, corner - Offset(a, a), corner - Offset(a, a - h), sw, StrokeCap.Round)
        }

        // Actions
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlacementButton("Cancelar", dark = false, onClick = onCancel)
                PlacementButton("Pegar aquí", dark = true) { onConfirm(left, top, width) }
            }
            Text(
                "Arrastra para mover · esquina azul para el tamaño",
                fontSize = 12.sp, color = Ui.muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Ui.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun PlacementButton(label: String, dark: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(if (dark) INK else Ui.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp)
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (dark) Ui.surface else INK)
    }
}
