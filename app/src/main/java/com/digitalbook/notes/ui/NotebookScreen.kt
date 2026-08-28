package com.digitalbook.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalbook.notes.data.InputMode
import com.digitalbook.notes.data.NotebookMeta
import com.digitalbook.notes.data.PageStyle
import com.digitalbook.notes.data.StrokeData
import com.digitalbook.notes.data.Tool
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun NotebookScreen(viewModel: NotebookViewModel = viewModel()) {
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop

    var pendingPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var pendingIsEraser by remember { mutableStateOf(false) }
    var lastTapAt by remember { mutableStateOf(0L) }

    val dragX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val edgeZonePx = with(density) { 32.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val pageAtDown = viewModel.currentPageIndex

                        val isDrawPointer = down.type == PointerType.Stylus || (
                            viewModel.inputMode == InputMode.FINGER &&
                                down.type == PointerType.Touch &&
                                down.position.x > edgeZonePx &&
                                down.position.x < maxWidthPx - edgeZonePx
                            )

                        if (isDrawPointer) {
                            down.consume()
                            val points = mutableListOf(down.position)
                            pendingIsEraser = viewModel.currentTool == Tool.ERASER
                            pendingPoints = points.toList()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    change?.consume()
                                    break
                                }
                                points.add(change.position)
                                pendingPoints = points.toList()
                                change.consume()
                            }
                            viewModel.commitStroke(pageAtDown, points, viewModel.currentTool)
                            pendingPoints = emptyList()
                        } else {
                            down.consume()
                            var isDragging = false
                            var longPressFired = false
                            val longPressJob = scope.launch {
                                delay(500)
                                longPressFired = true
                                viewModel.openLibrary()
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.pressed) {
                                    if (longPressFired) {
                                        change.consume()
                                        continue
                                    }
                                    val delta = change.positionChange()
                                    if (!isDragging) {
                                        val total = change.position - down.position
                                        if (total.getDistance() > touchSlop) {
                                            longPressJob.cancel()
                                            if (abs(total.x) > abs(total.y)) isDragging = true
                                        }
                                    }
                                    if (isDragging) {
                                        val proposed = dragX.value + delta.x
                                        val clamped = if (pageAtDown == 0) {
                                            proposed.coerceIn(-maxWidthPx, 0f)
                                        } else {
                                            proposed.coerceIn(-maxWidthPx, maxWidthPx)
                                        }
                                        scope.launch { dragX.snapTo(clamped) }
                                        change.consume()
                                    }
                                } else {
                                    longPressJob.cancel()
                                    if (!longPressFired) {
                                        if (isDragging) {
                                            val threshold = maxWidthPx * 0.25f
                                            when {
                                                dragX.value <= -threshold -> {
                                                    scope.launch {
                                                        dragX.animateTo(-maxWidthPx, tween(220))
                                                        viewModel.goToNextPage()
                                                        dragX.snapTo(0f)
                                                    }
                                                }
                                                dragX.value >= threshold && pageAtDown > 0 -> {
                                                    scope.launch {
                                                        dragX.animateTo(maxWidthPx, tween(220))
                                                        viewModel.goToPreviousPage()
                                                        dragX.snapTo(0f)
                                                    }
                                                }
                                                else -> {
                                                    scope.launch { dragX.animateTo(0f, tween(220)) }
                                                }
                                            }
                                        } else {
                                            val now = System.currentTimeMillis()
                                            if (now - lastTapAt < 300) {
                                                viewModel.toggleToolbar()
                                                lastTapAt = 0L
                                            } else {
                                                lastTapAt = now
                                            }
                                        }
                                    }
                                    break
                                }
                            }
                        }
                    }
                }
        ) {
            val progress = (dragX.value / maxWidthPx).coerceIn(-1f, 1f)
            val neighborStrokes = when {
                progress < 0f -> viewModel.pages.getOrNull(viewModel.currentPageIndex + 1) ?: emptyList()
                progress > 0f -> viewModel.pages.getOrNull(viewModel.currentPageIndex - 1) ?: emptyList()
                else -> emptyList()
            }

            val currentStrokes = viewModel.pages.getOrNull(viewModel.currentPageIndex) ?: emptyList()
            val pendingStroke = if (pendingPoints.isNotEmpty()) {
                StrokeData(
                    points = pendingPoints,
                    colorArgb = viewModel.pencilColorArgb,
                    widthPx = if (pendingIsEraser) viewModel.eraserWidthPx else viewModel.pencilWidthPx,
                    isEraser = pendingIsEraser
                )
            } else null

            NotebookFold(
                currentStrokes = currentStrokes,
                pendingStroke = pendingStroke,
                neighborStrokes = neighborStrokes,
                pageStyle = viewModel.pageStyle,
                progress = progress,
                density = density,
                modifier = Modifier.fillMaxSize()
            )

            AnimatedVisibility(
                visible = viewModel.toolbarVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            ) {
                ToolsPanel(viewModel = viewModel)
            }

            AnimatedVisibility(
                visible = viewModel.libraryVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                LibraryOverlay(viewModel = viewModel)
            }
        }
    }
}

/** Notebook picker shown on a long press: switch, create, or delete notebooks. */
@Composable
private fun LibraryOverlay(viewModel: NotebookViewModel) {
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = { viewModel.closeLibrary() }),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 12.dp,
            modifier = Modifier
                .width(300.dp)
                .clickable(onClick = {})
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Cuadernos",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF1A1A1A)
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    viewModel.notebooks.forEach { notebook ->
                        NotebookRow(
                            notebook = notebook,
                            selected = notebook.id == viewModel.currentNotebookId,
                            canDelete = viewModel.notebooks.size > 1,
                            deleteArmed = pendingDeleteId == notebook.id,
                            onOpen = { viewModel.switchNotebook(notebook.id) },
                            onDeleteTap = {
                                if (pendingDeleteId == notebook.id) {
                                    viewModel.deleteNotebook(notebook.id)
                                    pendingDeleteId = null
                                } else {
                                    pendingDeleteId = notebook.id
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.createNotebook() }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlusIcon(Color(0xFF1A1A1A), Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Nuevo cuaderno", fontSize = 14.sp, color = Color(0xFF1A1A1A))
                }
            }
        }
    }
}

@Composable
private fun NotebookRow(
    notebook: NotebookMeta,
    selected: Boolean,
    canDelete: Boolean,
    deleteArmed: Boolean,
    onOpen: () -> Unit,
    onDeleteTap: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFFF2F2F2) else Color.Transparent)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = notebook.name,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = Color(0xFF1A1A1A),
            modifier = Modifier.weight(1f)
        )
        if (deleteArmed) {
            Text(
                text = "¿Eliminar?",
                fontSize = 12.sp,
                color = Color(0xFFD32F2F),
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        if (canDelete) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (deleteArmed) Color(0xFFFFEBEE) else Color.Transparent)
                    .clickable(onClick = onDeleteTap),
                contentAlignment = Alignment.Center
            ) {
                TrashIcon(if (deleteArmed) Color(0xFFD32F2F) else Color(0xFF9B9B9B), Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TrashIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.22f, h * 0.28f),
            size = Size(w * 0.56f, h * 0.62f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = w * 0.09f)
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, h * 0.24f),
            end = Offset(w * 0.88f, h * 0.24f),
            strokeWidth = w * 0.09f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.40f, h * 0.10f),
            end = Offset(w * 0.60f, h * 0.10f),
            strokeWidth = w * 0.09f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun PlusIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(
            color = tint,
            start = Offset(w * 0.5f, h * 0.12f),
            end = Offset(w * 0.5f, h * 0.88f),
            strokeWidth = w * 0.14f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, h * 0.5f),
            end = Offset(w * 0.88f, h * 0.5f),
            strokeWidth = w * 0.14f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Renders the current page as a real book-style page fold while dragging:
 * the part of the sheet already "turned" bends away in 3D around a crease
 * that follows the finger, darkening near the bend, while the next/previous
 * page is revealed underneath.
 */
@Composable
private fun NotebookFold(
    currentStrokes: List<StrokeData>,
    pendingStroke: StrokeData?,
    neighborStrokes: List<StrokeData>,
    pageStyle: PageStyle,
    progress: Float,
    density: Density,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (progress == 0f) {
            PageContent(strokes = currentStrokes, pending = pendingStroke, pageStyle = pageStyle, modifier = Modifier.fillMaxSize())
            return@Box
        }

        val goingNext = progress < 0f
        val pivotFrac = if (goingNext) 1f + progress else progress
        val flapAngle = (abs(progress) * 78f).coerceAtMost(72f)
        val rotationSign = if (goingNext) -1f else 1f

        // Neighbor page underneath, with a soft shadow cast by the lifting fold.
        Box(Modifier.fillMaxSize()) {
            PageContent(strokes = neighborStrokes, pending = null, pageStyle = pageStyle, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * 0.07f
                val brush = if (goingNext) {
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent),
                        startX = x,
                        endX = x + w
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)),
                        startX = x - w,
                        endX = x
                    )
                }
                drawRect(brush = brush)
            }
        }

        // Part of the current page not yet folded: flat, but shaded near the crease.
        val fixedLeft = if (goingNext) 0f else pivotFrac
        val fixedRight = if (goingNext) pivotFrac else 1f
        Box(Modifier.fillMaxSize()) {
            ClippedPage(currentStrokes, pendingStroke, pageStyle, fixedLeft, fixedRight, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * 0.05f
                val brush = if (goingNext) {
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f)),
                        startX = x - w,
                        endX = x
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent),
                        startX = x,
                        endX = x + w
                    )
                }
                drawRect(brush = brush)
            }
        }

        // The part of the page being turned: bends away in 3D around the crease.
        val foldLeft = if (goingNext) pivotFrac else 0f
        val foldRight = if (goingNext) 1f else pivotFrac
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationY = rotationSign * flapAngle
                    cameraDistance = 8f * density.density
                    transformOrigin = TransformOrigin(pivotFrac, 0.5f)
                }
        ) {
            ClippedPage(currentStrokes, pendingStroke, pageStyle, foldLeft, foldRight, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * (foldRight - foldLeft)
                val shadeAlpha = (flapAngle / 90f) * 0.6f
                val brush = if (goingNext) {
                    Brush.horizontalGradient(
                        listOf(Color.Black.copy(alpha = shadeAlpha), Color.Transparent),
                        startX = x,
                        endX = x + w
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = shadeAlpha)),
                        startX = x - w,
                        endX = x
                    )
                }
                drawRect(brush = brush)
            }
        }
    }
}

@Composable
private fun PageContent(strokes: List<StrokeData>, pending: StrokeData?, pageStyle: PageStyle, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.graphicsLayer(alpha = 0.99f)) {
        drawPageBackground(pageStyle)
        strokes.forEach { drawStrokeData(it) }
        pending?.let { drawStrokeData(it) }
    }
}

@Composable
private fun ClippedPage(
    strokes: List<StrokeData>,
    pending: StrokeData?,
    pageStyle: PageStyle,
    clipLeftFrac: Float,
    clipRightFrac: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.graphicsLayer(alpha = 0.99f)) {
        clipRect(left = size.width * clipLeftFrac, right = size.width * clipRightFrac) {
            drawPageBackground(pageStyle)
            strokes.forEach { drawStrokeData(it) }
            pending?.let { drawStrokeData(it) }
        }
    }
}

private fun DrawScope.drawPageBackground(style: PageStyle) {
    if (style == PageStyle.BLANK) return
    val lineColor = Color(0x1F1A1A1A)
    val dotColor = Color(0x3D1A1A1A)
    val lineWidth = 1.dp.toPx()
    when (style) {
        PageStyle.BLANK -> Unit
        PageStyle.LINES -> {
            val spacing = 44.dp.toPx()
            var y = spacing
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = lineWidth)
                y += spacing
            }
        }
        PageStyle.GRID -> {
            val spacing = 40.dp.toPx()
            var y = spacing
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = lineWidth)
                y += spacing
            }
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
    }
}

private fun DrawScope.drawStrokeData(stroke: StrokeData) {
    if (stroke.points.isEmpty()) return
    drawPath(
        path = smoothPath(stroke.points),
        color = Color(stroke.colorArgb),
        style = Stroke(width = stroke.widthPx, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
        blendMode = if (stroke.isEraser) BlendMode.Clear else BlendMode.SrcOver
    )
}

private fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    val first = points.first()
    path.moveTo(first.x, first.y)
    if (points.size == 1) {
        path.lineTo(first.x + 0.01f, first.y + 0.01f)
        return path
    }
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) / 2f
        val midY = (prev.y + curr.y) / 2f
        path.quadraticTo(prev.x, prev.y, midX, midY)
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}

@Composable
private fun ToolButton(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val background = if (selected) Color(0xFF1A1A1A) else Color.White
    val tint = if (selected) Color.White else Color(0xFF1A1A1A)
    Box(
        modifier = Modifier
            .size(56.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon(tint)
    }
}

private val PENCIL_COLORS = listOf(
    0xFF1A1A1AL, // black
    0xFFD32F2FL, // red
    0xFF1565C0L, // blue
    0xFF2E7D32L, // green
    0xFFEF6C00L, // orange
    0xFF6A1B9AL // purple
)

@Composable
private fun ToolsPanel(viewModel: NotebookViewModel) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        modifier = Modifier.width(272.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolButton(selected = viewModel.currentTool == Tool.PENCIL, onClick = { viewModel.selectTool(Tool.PENCIL) }) { tint ->
                    PencilIcon(tint, Modifier.size(24.dp))
                }
                ToolButton(selected = viewModel.currentTool == Tool.ERASER, onClick = { viewModel.selectTool(Tool.ERASER) }) { tint ->
                    EraserIcon(tint, Modifier.size(24.dp))
                }
            }

            PanelLabel("Dibujar con")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolButton(selected = viewModel.inputMode == InputMode.PEN, onClick = { viewModel.changeInputMode(InputMode.PEN) }) { tint ->
                    PencilIcon(tint, Modifier.size(24.dp))
                }
                ToolButton(selected = viewModel.inputMode == InputMode.FINGER, onClick = { viewModel.changeInputMode(InputMode.FINGER) }) { tint ->
                    FingerIcon(tint, Modifier.size(24.dp))
                }
            }

            if (viewModel.currentTool == Tool.PENCIL) {
                PanelLabel("Color")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PENCIL_COLORS.forEach { argb ->
                        ColorSwatch(
                            color = Color(argb),
                            selected = viewModel.pencilColorArgb == argb,
                            onClick = { viewModel.setPencilColor(argb) }
                        )
                    }
                }

                PanelLabel("Grosor del lápiz")
                ThicknessSlider(
                    value = viewModel.pencilWidthPx,
                    onValueChange = { viewModel.setPencilWidth(it) },
                    valueRange = 2f..14f,
                    dotColor = Color(viewModel.pencilColorArgb)
                )
            } else {
                PanelLabel("Grosor del borrador")
                ThicknessSlider(
                    value = viewModel.eraserWidthPx,
                    onValueChange = { viewModel.setEraserWidth(it) },
                    valueRange = 20f..80f,
                    dotColor = Color(0xFFBDBDBD)
                )
            }

            PanelLabel("Papel")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PageStyle.entries.forEach { style ->
                    val selected = viewModel.pageStyle == style
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF1A1A1A) else Color(0xFFF2F2F2))
                            .clickable { viewModel.changePageStyle(style) },
                        contentAlignment = Alignment.Center
                    ) {
                        PageStyleIcon(
                            style = style,
                            tint = if (selected) Color.White else Color(0xFF1A1A1A),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF6B6B6B))
}

@Composable
private fun ThicknessSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    dotColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val previewSize = (10 + (value / valueRange.endInclusive) * 18).dp
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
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
                thumbColor = Color(0xFF1A1A1A),
                activeTrackColor = Color(0xFF1A1A1A),
                inactiveTrackColor = Color(0xFFE0E0E0)
            )
        )
    }
}

@Composable
private fun ColorSwatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (selected) Color(0xFFEDEDED) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 18.dp else 22.dp)
                .clip(CircleShape)
                .background(color)
                .then(if (selected) Modifier.border(2.dp, Color(0xFF1A1A1A), CircleShape) else Modifier)
        )
    }
}

@Composable
private fun PageStyleIcon(style: PageStyle, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.1f, h * 0.1f),
            size = Size(w * 0.8f, h * 0.8f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = w * 0.07f)
        )
        when (style) {
            PageStyle.BLANK -> Unit
            PageStyle.LINES -> {
                for (i in 1..2) {
                    val y = h * 0.1f + h * 0.8f * (i / 3f)
                    drawLine(tint, Offset(w * 0.22f, y), Offset(w * 0.78f, y), strokeWidth = w * 0.05f)
                }
            }
            PageStyle.GRID -> {
                for (i in 1..2) {
                    val y = h * 0.1f + h * 0.8f * (i / 3f)
                    drawLine(tint, Offset(w * 0.14f, y), Offset(w * 0.86f, y), strokeWidth = w * 0.045f)
                }
                for (i in 1..2) {
                    val x = w * 0.1f + w * 0.8f * (i / 3f)
                    drawLine(tint, Offset(x, h * 0.14f), Offset(x, h * 0.86f), strokeWidth = w * 0.045f)
                }
            }
            PageStyle.DOTS -> {
                for (iy in 0..2) {
                    for (ix in 0..2) {
                        val x = w * 0.28f + ix * (w * 0.22f)
                        val y = h * 0.28f + iy * (h * 0.22f)
                        drawCircle(tint, radius = w * 0.05f, center = Offset(x, y))
                    }
                }
            }
        }
    }
}

@Composable
private fun PencilIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = size.minDimension
        drawLine(
            color = tint,
            start = Offset(s * 0.20f, s * 0.85f),
            end = Offset(s * 0.72f, s * 0.25f),
            strokeWidth = s * 0.16f,
            cap = StrokeCap.Round
        )
        val tip = Path().apply {
            moveTo(s * 0.72f, s * 0.25f)
            lineTo(s * 0.95f, s * 0.05f)
            lineTo(s * 0.84f, s * 0.30f)
            close()
        }
        drawPath(tip, color = tint)
    }
}

@Composable
private fun FingerIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val fistCenter = Offset(w * 0.40f, h * 0.70f)

        // fist / palm
        drawCircle(color = tint, radius = w * 0.24f, center = fistCenter)

        // extended index finger, pointing diagonally up-right
        rotate(degrees = -35f, pivot = fistCenter) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(fistCenter.x - w * 0.09f, fistCenter.y - h * 0.62f),
                size = Size(w * 0.18f, h * 0.60f),
                cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
            )
        }
    }
}

@Composable
private fun EraserIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.28f),
            size = Size(w * 0.68f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = w * 0.11f)
        )
    }
}
