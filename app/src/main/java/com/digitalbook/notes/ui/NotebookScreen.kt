package com.digitalbook.notes.ui

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalbook.notes.data.EraserMode
import com.digitalbook.notes.data.InputMode
import com.digitalbook.notes.data.PageStyle
import com.digitalbook.notes.data.StickerKind
import com.digitalbook.notes.data.StrokeData
import com.digitalbook.notes.data.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private class LaserTrail(val points: List<Offset>, val endedAt: Long)

private const val LASER_HOLD_MS = 350L
private const val LASER_FADE_MS = 700L
private const val SHAPE_HOLD_MS = 550L

@Composable
fun NotebookScreen(viewModel: NotebookViewModel = viewModel()) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop

    // Everything being drawn right now is in page coordinates (independent of zoom).
    var pendingPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var pendingIsEraser by remember { mutableStateOf(false) }
    var lassoPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var laserPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val laserTrails = remember { mutableStateListOf<LaserTrail>() }
    var laserClock by remember { mutableLongStateOf(0L) }
    var eraserCursor by remember { mutableStateOf<Offset?>(null) }

    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var stickerEditor by remember { mutableStateOf<StickerKind?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Zoom: the page is shown scaled by [zoom] and shifted by [pan] (screen pixels).
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    val pxPerCm = rememberPxPerCm()
    PaperMetrics.pxPerMm = pxPerCm / 10f

    val dragX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importPhoto(uri)
    }

    LaunchedEffect(viewModel.currentPageIndex) {
        zoom = 1f
        pan = Offset.Zero
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(2200)
            message = null
        }
    }
    // Laser trails fade out on their own.
    LaunchedEffect(laserTrails.size) {
        while (laserTrails.isNotEmpty()) {
            withFrameMillis { }
            laserClock = SystemClock.uptimeMillis()
            laserTrails.removeAll { laserClock - it.endedAt > LASER_HOLD_MS + LASER_FADE_MS }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Ui.page)
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val edgeZonePx = with(density) { 32.dp.toPx() }
        val snapPx = with(density) { 28.dp.toPx() }
        val holdSlopPx = with(density) { 6.dp.toPx() }
        val handlePx = with(density) { 16.dp.toPx() }
        val screenCenter = Offset(widthPx / 2f, heightPx * 0.42f)
        val panelMaxHeight = maxHeight * 0.8f

        fun toPage(p: Offset) = (p - pan) / zoom
        fun clampPan(p: Offset, z: Float) = Offset(
            p.x.coerceIn(widthPx - widthPx * z, 0f),
            p.y.coerceIn(heightPx - heightPx * z, 0f)
        )
        fun resetZoom() {
            zoom = 1f
            pan = Offset.Zero
        }

        /** Two-finger pinch: zooms around the fingers and pans. Runs until every finger lifts. */
        suspend fun AwaitPointerEventScope.pinchZoom() {
            var prevCentroid: Offset? = null
            var prevSpan = 0f
            var prevCount = 0
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                val centroid = pressed.fold(Offset.Zero) { acc, c -> acc + c.position } / pressed.size.toFloat()
                val span = if (pressed.size >= 2) pressed.map { (it.position - centroid).getDistance() }.average().toFloat() else 0f
                val last = prevCentroid
                if (last != null && pressed.size == prevCount) {
                    val newZoom = if (pressed.size >= 2 && prevSpan > 0f) (zoom * span / prevSpan).coerceIn(1f, 5f) else zoom
                    val pagePoint = (last - pan) / zoom
                    zoom = newZoom
                    pan = clampPan(centroid - pagePoint * newZoom, newZoom)
                }
                prevCentroid = centroid
                prevSpan = span
                prevCount = pressed.size
                event.changes.forEach { it.consume() }
            }
            if (zoom < 1.03f) resetZoom()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val pageAtDown = viewModel.currentPageIndex
                        val isFinger = down.type == PointerType.Touch
                        val isDrawPointer = down.type == PointerType.Stylus || (
                            viewModel.inputMode == InputMode.FINGER && isFinger &&
                                down.position.x > edgeZonePx && down.position.x < widthPx - edgeZonePx
                            )
                        down.consume()
                        val tool = viewModel.currentTool

                        if (!isDrawPointer) {
                            // Finger in pen mode: turn pages, pan when zoomed, pinch to zoom, hold for the library.
                            var isDragging = false
                            var longPressFired = false
                            val longPressJob = scope.launch {
                                delay(500)
                                longPressFired = true
                                viewModel.openLibrary()
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2 && !longPressFired) {
                                    longPressJob.cancel()
                                    scope.launch { dragX.animateTo(0f, tween(150)) }
                                    pinchZoom()
                                    break
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    longPressJob.cancel()
                                    if (!longPressFired && isDragging && zoom <= 1.01f) {
                                        val threshold = widthPx * 0.25f
                                        when {
                                            dragX.value <= -threshold -> scope.launch {
                                                dragX.animateTo(-widthPx, tween(220))
                                                viewModel.goToNextPage()
                                                dragX.snapTo(0f)
                                            }
                                            dragX.value >= threshold && pageAtDown > 0 -> scope.launch {
                                                dragX.animateTo(widthPx, tween(220))
                                                viewModel.goToPreviousPage()
                                                dragX.snapTo(0f)
                                            }
                                            else -> scope.launch { dragX.animateTo(0f, tween(220)) }
                                        }
                                    }
                                    break
                                }
                                if (longPressFired) {
                                    change.consume()
                                    continue
                                }
                                val delta = change.positionChange()
                                if (!isDragging) {
                                    val total = change.position - down.position
                                    if (total.getDistance() > touchSlop) {
                                        longPressJob.cancel()
                                        isDragging = zoom > 1.01f || abs(total.x) > abs(total.y)
                                    }
                                }
                                if (isDragging) {
                                    if (zoom > 1.01f) {
                                        pan = clampPan(pan + delta, zoom)
                                    } else {
                                        val proposed = dragX.value + delta.x
                                        val clamped = if (pageAtDown == 0) proposed.coerceIn(-widthPx, 0f) else proposed.coerceIn(-widthPx, widthPx)
                                        scope.launch { dragX.snapTo(clamped) }
                                    }
                                    change.consume()
                                }
                            }
                            return@awaitEachGesture
                        }

                        /** For finger drawing, a second finger turns the gesture into a pinch. */
                        suspend fun AwaitPointerEventScope.secondFinger(event: androidx.compose.ui.input.pointer.PointerEvent): Boolean {
                            if (!isFinger || event.changes.count { it.pressed } < 2) return false
                            pendingPoints = emptyList()
                            lassoPoints = emptyList()
                            laserPoints = emptyList()
                            eraserCursor = null
                            pinchZoom()
                            return true
                        }

                        when {
                            tool == Tool.ERASER && viewModel.eraserMode == EraserMode.STROKE -> {
                                var last = toPage(down.position)
                                eraserCursor = down.position
                                viewModel.beginStrokeErase(pageAtDown)
                                viewModel.eraseStrokesAlong(pageAtDown, last, last)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (secondFinger(event)) break
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break
                                    val p = toPage(change.position)
                                    viewModel.eraseStrokesAlong(pageAtDown, last, p)
                                    last = p
                                    eraserCursor = change.position
                                    change.consume()
                                }
                                viewModel.endStrokeErase()
                                eraserCursor = null
                            }

                            tool == Tool.LASSO -> {
                                val start = toPage(down.position)
                                val sel = viewModel.selection
                                val handleHit = sel != null && (start - sel.bounds.bottomRight).getDistance() < handlePx * 2f / zoom
                                val insideHit = sel != null && sel.bounds.inflate(12f / zoom).contains(start)
                                if (sel != null && (handleHit || insideHit)) {
                                    // Move, or resize from the corner handle.
                                    val box = sel.bounds
                                    viewModel.beginSelectionDrag()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        val p = toPage(change.position)
                                        if (handleHit) {
                                            val sx = (p.x - box.left) / box.width.coerceAtLeast(1f)
                                            val sy = (p.y - box.top) / box.height.coerceAtLeast(1f)
                                            viewModel.updateSelectionDrag(Offset.Zero, maxOf(sx, sy).coerceIn(0.1f, 12f))
                                        } else {
                                            viewModel.updateSelectionDrag(p - start, 1f)
                                        }
                                        change.consume()
                                    }
                                    viewModel.endSelectionDrag()
                                } else {
                                    viewModel.clearSelection()
                                    val points = mutableListOf(start)
                                    lassoPoints = points.toList()
                                    var aborted = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (secondFinger(event)) { aborted = true; break }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        points.add(toPage(change.position))
                                        lassoPoints = points.toList()
                                        change.consume()
                                    }
                                    if (!aborted) viewModel.selectInLasso(points)
                                    lassoPoints = emptyList()
                                }
                            }

                            tool == Tool.LASER -> {
                                val points = mutableListOf(toPage(down.position))
                                laserPoints = points.toList()
                                var aborted = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (secondFinger(event)) { aborted = true; break }
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break
                                    points.add(toPage(change.position))
                                    laserPoints = points.toList()
                                    change.consume()
                                }
                                if (!aborted) laserTrails.add(LaserTrail(points, SystemClock.uptimeMillis()))
                                laserPoints = emptyList()
                            }

                            else -> {
                                // Pen or pixel eraser.
                                pendingIsEraser = tool == Tool.ERASER
                                // Starting a pen stroke right against the ruler's edge draws a straight line along it.
                                val snap = viewModel.rulerSize?.takeIf { !pendingIsEraser }?.let {
                                    rulerSnapLine(down.position, viewModel.rulerCenter, viewModel.rulerAngle, it, pxPerCm, snapPx)
                                }
                                val points = mutableListOf(toPage(snap?.project(down.position) ?: down.position))
                                pendingPoints = points.toList()
                                if (pendingIsEraser) eraserCursor = down.position
                                // Holding the pen still at the end of a stroke turns it into a clean shape.
                                val canShape = !pendingIsEraser && snap == null
                                var anchor = down.position
                                var anchorTime = SystemClock.uptimeMillis()
                                var shaped = false
                                var aborted = false
                                fun tryShape() {
                                    if (!canShape || shaped || points.size < 5) return
                                    if (SystemClock.uptimeMillis() - anchorTime < SHAPE_HOLD_MS) return
                                    val shape = recognizeShape(points) ?: return
                                    shaped = true
                                    points.clear()
                                    points.addAll(shape)
                                    pendingPoints = points.toList()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                while (true) {
                                    val event = withTimeoutOrNull(100) { awaitPointerEvent() }
                                    if (event == null) {
                                        tryShape()
                                        continue
                                    }
                                    if (secondFinger(event)) { aborted = true; break }
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break
                                    change.consume()
                                    if ((change.position - anchor).getDistance() > holdSlopPx) {
                                        anchor = change.position
                                        anchorTime = SystemClock.uptimeMillis()
                                    } else {
                                        tryShape()
                                    }
                                    if (shaped) continue
                                    if (snap != null) {
                                        if (points.size > 1) points.removeAt(points.lastIndex)
                                        points.add(toPage(snap.project(change.position)))
                                    } else {
                                        points.add(toPage(change.position))
                                    }
                                    pendingPoints = points.toList()
                                    if (pendingIsEraser) eraserCursor = change.position
                                }
                                if (!aborted) viewModel.commitStroke(pageAtDown, points, tool)
                                pendingPoints = emptyList()
                                eraserCursor = null
                            }
                        }
                    }
                }
        ) {
            val progress = (dragX.value / widthPx).coerceIn(-1f, 1f)
            val current = viewModel.pages.getOrNull(viewModel.currentPageIndex)
            val neighbor = when {
                progress < 0f -> viewModel.pages.getOrNull(viewModel.currentPageIndex + 1)
                progress > 0f -> viewModel.pages.getOrNull(viewModel.currentPageIndex - 1)
                else -> null
            }
            val pendingStroke = if (pendingPoints.isNotEmpty()) {
                StrokeData(
                    points = pendingPoints,
                    colorArgb = viewModel.pencilColorArgb,
                    widthPx = if (pendingIsEraser) viewModel.eraserWidthPx else viewModel.pencilWidthPx * viewModel.brush.widthScale,
                    isEraser = pendingIsEraser,
                    brush = viewModel.brush
                )
            } else null

            // The page, zoomed and panned.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                NotebookFold(
                    current = current,
                    neighbor = neighbor,
                    pending = pendingStroke,
                    pageStyle = viewModel.pageStyle,
                    dark = Ui.dark,
                    progress = progress,
                    density = density,
                    modifier = Modifier.fillMaxSize()
                )

                // Lasso, selection box and laser trails, in page coordinates.
                Canvas(Modifier.fillMaxSize()) {
                    val blue = Color(0xFF1A73E8)
                    val px = 1f / zoom
                    if (lassoPoints.size > 1) {
                        val path = Path().apply {
                            moveTo(lassoPoints[0].x, lassoPoints[0].y)
                            lassoPoints.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, blue.copy(alpha = 0.08f))
                        drawPath(path, blue, style = Stroke(2.dp.toPx() * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * px, 10f * px))))
                    }
                    viewModel.selection?.let { sel ->
                        val box = sel.bounds.inflate(8f * px)
                        drawRect(blue.copy(alpha = 0.05f), box.topLeft, box.size)
                        drawRect(
                            blue, box.topLeft, box.size,
                            style = Stroke(1.5.dp.toPx() * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f * px, 10f * px)))
                        )
                        val c = sel.bounds.bottomRight
                        drawCircle(Color.White, handlePx * px, c)
                        drawCircle(blue, handlePx * px, c, style = Stroke(2.5.dp.toPx() * px))
                        val a = handlePx * px * 0.45f
                        drawLine(blue, c - Offset(a, a), c + Offset(a, a), 2.dp.toPx() * px, StrokeCap.Round)
                    }
                    fun laser(points: List<Offset>, alpha: Float) {
                        if (points.isEmpty() || alpha <= 0f) return
                        val path = smoothPath(points)
                        val red = Color(0xFFFF3B30)
                        drawPath(path, red.copy(alpha = 0.22f * alpha), style = Stroke(16.dp.toPx() * px, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, red.copy(alpha = alpha), style = Stroke(4.dp.toPx() * px, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, Color.White.copy(alpha = 0.8f * alpha), style = Stroke(1.5.dp.toPx() * px, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    laserTrails.forEach { t ->
                        val age = laserClock - t.endedAt - LASER_HOLD_MS
                        laser(t.points, if (age <= 0) 1f else 1f - age / LASER_FADE_MS.toFloat())
                    }
                    laser(laserPoints, 1f)
                }
            }

            eraserCursor?.let { cursor ->
                Canvas(Modifier.fillMaxSize()) {
                    val r = viewModel.eraserWidthPx / 2f * zoom
                    drawCircle(Color(0x22000000), r, cursor)
                    drawCircle(if (Ui.dark) Color(0x88FFFFFF) else Color(0x88000000), r, cursor, style = Stroke(width = 1.5.dp.toPx()))
                }
            }

            GeometryOverlay(
                viewModel = viewModel,
                pxPerCm = pxPerCm,
                inkArgb = viewModel.pencilColorArgb,
                onArc = { arc ->
                    pendingIsEraser = false
                    pendingPoints = arc.map(::toPage)
                },
                onArcEnd = { arc ->
                    viewModel.commitStroke(viewModel.currentPageIndex, arc.map(::toPage), Tool.PENCIL)
                    pendingPoints = emptyList()
                }
            )

            // Top: page indicator, zoom level, selection actions.
            TopOverlays(
                viewModel = viewModel,
                zoom = zoom,
                onResetZoom = { resetZoom() },
                onRecolor = { sheet = Sheet.PALETTE },
                onSaveSticker = {
                    if (viewModel.selectionToSticker(widthPx)) message = "Guardado en Stickers › Dibujos"
                }
            )

            // Light dim behind pop-up sheets; tapping it closes them.
            if (sheet != Sheet.NONE) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (sheet == Sheet.BRUSH || sheet == Sheet.PALETTE) 0.08f else 0.25f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { sheet = Sheet.NONE }
                        )
                )
            }

            QuickBar(
                viewModel = viewModel,
                onOpenSheet = { sheet = if (sheet == it) Sheet.NONE else it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            )

            val aboveBar = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 92.dp, start = 8.dp, end = 8.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            val centered = Modifier
                .align(Alignment.Center)
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 96.dp)
            AnimatedVisibility(sheet == Sheet.BRUSH, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut(), modifier = aboveBar) {
                BrushSheet(
                    viewModel,
                    onPicked = { sheet = Sheet.NONE },
                    onLaser = {
                        viewModel.selectTool(Tool.LASER)
                        sheet = Sheet.NONE
                    }
                )
            }
            AnimatedVisibility(sheet == Sheet.PALETTE, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut(), modifier = aboveBar) {
                PaletteSheet(
                    selected = viewModel.pencilColorArgb,
                    onPick = {
                        viewModel.setPencilColor(it)
                        sheet = Sheet.NONE
                    }
                )
            }
            AnimatedVisibility(sheet == Sheet.SETTINGS, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut(), modifier = centered) {
                ToolsPanel(
                    viewModel = viewModel,
                    maxHeight = panelMaxHeight,
                    onOpenLibrary = {
                        sheet = Sheet.NONE
                        viewModel.openLibrary()
                    },
                    onRuler = { viewModel.showRuler(if (viewModel.rulerSize == it) null else it, screenCenter) },
                    onCompass = { viewModel.showCompass(!viewModel.compassVisible, screenCenter, pxPerCm * 3f) },
                    onStickers = { sheet = Sheet.STICKERS },
                    onPages = {
                        sheet = Sheet.NONE
                        viewModel.openPages()
                    },
                    onPhoto = {
                        sheet = Sheet.NONE
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onExport = { sheet = Sheet.EXPORT }
                )
            }
            AnimatedVisibility(sheet == Sheet.STICKERS, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut(), modifier = centered) {
                StickerSheet(
                    viewModel = viewModel,
                    onCreate = { stickerEditor = it; sheet = Sheet.NONE },
                    onPick = { sheet = Sheet.NONE; viewModel.startPlacing(it) }
                )
            }
            AnimatedVisibility(sheet == Sheet.EXPORT, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut(), modifier = centered) {
                ExportSheet(
                    pageNumber = viewModel.currentPageIndex + 1,
                    pageCount = viewModel.pages.size,
                    onPdf = {
                        sheet = Sheet.NONE
                        busy = true
                        val pages = viewModel.pagesForExport()
                        val style = viewModel.pageStyle
                        val name = viewModel.currentNotebookName
                        scope.launch {
                            val file = runCatching {
                                withContext(Dispatchers.Default) {
                                    Exporter.pdf(context, name, pages, style, widthPx.toInt(), heightPx.toInt(), density)
                                }
                            }.getOrNull()
                            busy = false
                            if (file != null) Exporter.share(context, file, "application/pdf") else message = "No se pudo exportar"
                        }
                    },
                    onImage = {
                        sheet = Sheet.NONE
                        busy = true
                        val page = viewModel.currentPage.toPage()
                        val number = viewModel.currentPageIndex + 1
                        val style = viewModel.pageStyle
                        val name = viewModel.currentNotebookName
                        scope.launch {
                            val file = runCatching {
                                withContext(Dispatchers.Default) {
                                    Exporter.png(context, name, number, page, style, widthPx.toInt(), heightPx.toInt(), density)
                                }
                            }.getOrNull()
                            busy = false
                            if (file != null) Exporter.share(context, file, "image/png") else message = "No se pudo exportar"
                        }
                    }
                )
            }

            viewModel.placing?.let { item ->
                PlacementOverlay(
                    item = item,
                    onCancel = { viewModel.cancelPlacing() },
                    onConfirm = { left, top, width ->
                        viewModel.confirmPlacing((left - pan.x) / zoom, (top - pan.y) / zoom, width / zoom)
                    }
                )
            }

            AnimatedVisibility(visible = stickerEditor != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                // Keep the last kind while fading out.
                val kind = remember { mutableStateOf(StickerKind.NOTE) }
                stickerEditor?.let { kind.value = it }
                StickerEditor(
                    kind = kind.value,
                    viewModel = viewModel,
                    onSaved = { saved ->
                        stickerEditor = null
                        viewModel.startPlacing(saved)
                    },
                    onClose = { stickerEditor = null }
                )
            }

            AnimatedVisibility(visible = viewModel.pagesVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                PagesScreen(viewModel = viewModel, pageWidthPx = widthPx, pageHeightPx = heightPx)
            }

            AnimatedVisibility(visible = viewModel.libraryVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                LibraryScreen(viewModel = viewModel)
            }

            if (busy) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Preparando…", color = Ui.ink, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Ui.surface).padding(horizontal = 22.dp, vertical = 14.dp)
                    )
                }
            }

            message?.let { text ->
                Text(
                    text, color = Ui.surface, fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Ui.ink)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Page number (tap for all pages), zoom level (tap to reset) and the lasso selection's actions. */
@Composable
private fun TopOverlays(
    viewModel: NotebookViewModel,
    zoom: Float,
    onResetZoom: () -> Unit,
    onRecolor: () -> Unit,
    onSaveSticker: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val page = viewModel.pages.getOrNull(viewModel.currentPageIndex)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .shadow(4.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Ui.surface.copy(alpha = 0.94f))
                .clickable { viewModel.openPages() }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (page != null && page.bookmark != 0L) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(page.bookmark)))
            }
            Text(
                "${viewModel.currentPageIndex + 1} / ${viewModel.pages.size}",
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ui.ink
            )
        }

        if (zoom > 1.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .shadow(4.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ui.surface.copy(alpha = 0.94f))
                    .clickable(onClick = onResetZoom)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${(zoom * 100).roundToInt()} %", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ui.ink)
                CloseIcon(Ui.muted, Modifier.size(9.dp))
            }
        }

        if (viewModel.selection != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 44.dp)
                    .shadow(8.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(Ui.surface)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SelectionAction("Color", onRecolor) { PaletteDot(Modifier.size(20.dp)) }
                SelectionAction("Copiar", { viewModel.duplicateSelection() }) { CopyIcon(Ui.ink, Modifier.size(20.dp)) }
                SelectionAction("Sticker", onSaveSticker) { StickyNoteIcon(Ui.ink, Modifier.size(20.dp)) }
                SelectionAction("Borrar", { viewModel.deleteSelection() }) { TrashIcon(Color(0xFFD32F2F), Modifier.size(20.dp)) }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable { viewModel.clearSelection() },
                    contentAlignment = Alignment.Center
                ) { CloseIcon(Ui.muted, Modifier.size(11.dp)) }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        icon()
        Text(label, fontSize = 11.sp, color = Ui.ink)
    }
}

@Composable
private fun PaletteDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
    )
}

/** Share the notebook as a PDF, or this page as a picture. */
@Composable
private fun ExportSheet(pageNumber: Int, pageCount: Int, onPdf: () -> Unit, onImage: () -> Unit) {
    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .width(320.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Exportar y compartir", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink)
            ExportOption(
                title = "Cuaderno en PDF",
                subtitle = if (pageCount == 1) "1 página" else "$pageCount páginas",
                onClick = onPdf
            )
            ExportOption(title = "Esta página como imagen", subtitle = "Página $pageNumber · PNG", onClick = onImage)
            Text(
                "Podrás enviarlo por WhatsApp, correo, Drive o guardarlo en Archivos.",
                fontSize = 12.sp, color = Ui.muted
            )
        }
    }
}

@Composable
private fun ExportOption(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ui.chip)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShareIcon(Ui.ink, Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Ui.ink)
            Text(subtitle, fontSize = 12.sp, color = Ui.muted)
        }
    }
}

/**
 * The current page as a book-style page fold while dragging: the part already "turned"
 * bends away in 3D around a crease that follows the finger, revealing the next page.
 */
@Composable
private fun NotebookFold(
    current: PageState?,
    neighbor: PageState?,
    pending: StrokeData?,
    pageStyle: PageStyle,
    dark: Boolean,
    progress: Float,
    density: Density,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (progress == 0f) {
            PageContent(current, pending, pageStyle, dark, 0f, 1f, Modifier.fillMaxSize())
            return@Box
        }

        val goingNext = progress < 0f
        val pivotFrac = if (goingNext) 1f + progress else progress
        val flapAngle = (abs(progress) * 78f).coerceAtMost(72f)
        val rotationSign = if (goingNext) -1f else 1f

        // Neighbor page underneath, with a soft shadow cast by the lifting fold.
        Box(Modifier.fillMaxSize()) {
            PageContent(neighbor, null, pageStyle, dark, 0f, 1f, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * 0.07f
                drawRect(
                    brush = if (goingNext) Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent), startX = x, endX = x + w)
                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)), startX = x - w, endX = x)
                )
            }
        }

        // Part of the current page not yet folded: flat, but shaded near the crease.
        Box(Modifier.fillMaxSize()) {
            PageContent(current, pending, pageStyle, dark, if (goingNext) 0f else pivotFrac, if (goingNext) pivotFrac else 1f, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * 0.05f
                drawRect(
                    brush = if (goingNext) Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f)), startX = x - w, endX = x)
                    else Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent), startX = x, endX = x + w)
                )
            }
        }

        // The part of the page being turned.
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
            PageContent(current, pending, pageStyle, dark, foldLeft, foldRight, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width * pivotFrac
                val w = size.width * (foldRight - foldLeft)
                val shadeAlpha = (flapAngle / 90f) * 0.6f
                drawRect(
                    brush = if (goingNext) Brush.horizontalGradient(listOf(Color.Black.copy(alpha = shadeAlpha), Color.Transparent), startX = x, endX = x + w)
                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = shadeAlpha)), startX = x - w, endX = x)
                )
            }
        }
    }
}

/**
 * One page, optionally clipped to a horizontal band (for the page fold). Paper, photos and
 * notes are on one layer; ink on its own, so the eraser never eats into the paper.
 */
@Composable
private fun PageContent(
    page: PageState?,
    pending: StrokeData?,
    pageStyle: PageStyle,
    dark: Boolean,
    clipLeftFrac: Float,
    clipRightFrac: Float,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            clipRect(left = size.width * clipLeftFrac, right = size.width * clipRightFrac) {
                drawPageBackground(pageStyle, dark)
                if (page != null) drawPageUnderlay(page.images, page.notes, page.bookmark)
            }
        }
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            clipRect(left = size.width * clipLeftFrac, right = size.width * clipRightFrac) {
                drawInk(page?.strokes ?: emptyList(), pending, dark)
            }
        }
    }
}

internal enum class Sheet { NONE, BRUSH, PALETTE, SETTINGS, STICKERS, EXPORT }

/** Everything that isn't used every few seconds. */
@Composable
private fun ToolsPanel(
    viewModel: NotebookViewModel,
    maxHeight: androidx.compose.ui.unit.Dp,
    onOpenLibrary: () -> Unit,
    onRuler: (RulerSize) -> Unit,
    onCompass: () -> Unit,
    onStickers: () -> Unit,
    onPages: () -> Unit,
    onPhoto: () -> Unit,
    onExport: () -> Unit
) {
    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .width(336.dp)
            // Swallow taps on the panel so they don't close it.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Notebooks
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ui.chip)
                    .clickable(onClick = onOpenLibrary)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val current = viewModel.notebooks.firstOrNull { it.id == viewModel.currentNotebookId }
                if (current != null) {
                    BookCover(
                        name = "",
                        colorArgb = current.coverArgb,
                        design = current.coverDesign,
                        showLabel = false,
                        shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                        modifier = Modifier.width(34.dp).height(46.dp)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(current?.name ?: "", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ui.ink, maxLines = 1)
                    Text("Mi biblioteca", fontSize = 12.sp, color = Ui.muted)
                }
                Text("›", fontSize = 24.sp, color = Ui.muted)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip("Páginas", false, onPages, Modifier.weight(1f)) { tint -> PagesIcon(tint, Modifier.size(22.dp)) }
                OptionChip("Stickers", false, onStickers, Modifier.weight(1f)) { tint -> StickyNoteIcon(tint, Modifier.size(22.dp)) }
                OptionChip("Foto", false, onPhoto, Modifier.weight(1f)) { tint -> PhotoIcon(tint, Modifier.size(22.dp)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip("Exportar", false, onExport, Modifier.weight(1f)) { tint -> ShareIcon(tint, Modifier.size(22.dp)) }
                OptionChip(
                    if (viewModel.darkMode) "Modo claro" else "Modo oscuro", false, { viewModel.toggleDarkMode() }, Modifier.weight(1f)
                ) { tint -> if (viewModel.darkMode) SunIcon(tint, Modifier.size(22.dp)) else MoonIcon(tint, Modifier.size(22.dp)) }
            }

            PanelLabel("Regla")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RulerSize.entries.forEach { size ->
                    OptionChip(size.label, viewModel.rulerSize == size, { onRuler(size) }, Modifier.weight(1f)) { tint ->
                        RulerIcon(tint, size, Modifier.size(22.dp))
                    }
                }
            }
            OptionChip(
                label = if (viewModel.compassVisible) "Quitar compás" else "Compás",
                selected = viewModel.compassVisible,
                onClick = onCompass,
                modifier = Modifier.fillMaxWidth()
            ) { tint -> CompassIcon(tint, Modifier.size(22.dp)) }

            PanelLabel("Escribir con")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionChip("Dedo", viewModel.inputMode == InputMode.FINGER, { viewModel.changeInputMode(InputMode.FINGER) }, Modifier.weight(1f)) { tint ->
                    FingerIcon(tint, Modifier.size(22.dp))
                }
                OptionChip("Lápiz óptico", viewModel.inputMode == InputMode.PEN, { viewModel.changeInputMode(InputMode.PEN) }, Modifier.weight(1f)) { tint ->
                    StylusIcon(tint, Modifier.size(22.dp))
                }
            }

            PanelLabel("Grosor del borrador")
            ThicknessSlider(
                value = viewModel.eraserWidthPx,
                onValueChange = { viewModel.setEraserWidth(it) },
                valueRange = 20f..80f,
                dotColor = Ui.disabled
            )

            PanelLabel("Papel")
            PageStyle.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { style ->
                        OptionChip(style.label, viewModel.pageStyle == style, { viewModel.changePageStyle(style) }, Modifier.weight(1f)) { tint ->
                            PageStyleIcon(style, tint, Modifier.size(28.dp))
                        }
                    }
                }
            }
            Text(
                "Consejo: mantén el lápiz quieto al terminar un trazo para convertirlo en figura perfecta. Pellizca con dos dedos para hacer zoom.",
                fontSize = 12.sp, color = Ui.muted
            )
        }
    }
}

/**
 * The always-visible bar: pen (tap again for pen types and the laser), eraser, lasso; then
 * colors (or eraser modes); then undo, redo and the rest of the options.
 */
@Composable
private fun QuickBar(viewModel: NotebookViewModel, onOpenSheet: (Sheet) -> Unit, modifier: Modifier = Modifier) {
    val tool = viewModel.currentTool
    val penOn = tool == Tool.PENCIL || tool == Tool.LASER
    Surface(
        color = Ui.surface,
        shape = RoundedCornerShape(28.dp),
        shadowElevation = 10.dp,
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 8.dp)
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            // Touches on the bar's background must not draw on the page underneath.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
    ) {
        BoxWithConstraints {
            val compact = maxWidth < 400.dp
            val buttonSize = if (compact) 38.dp else 42.dp
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarButton(
                    selected = penOn,
                    size = buttonSize,
                    onClick = { if (penOn) onOpenSheet(Sheet.BRUSH) else viewModel.selectTool(Tool.PENCIL) }
                ) { tint ->
                    if (tool == Tool.LASER) LaserIcon(tint, Modifier.size(22.dp))
                    else BrushIcon(viewModel.brush, if (penOn) tint else inkOnPaper(viewModel.pencilColorArgb, Ui.dark), Modifier.size(22.dp))
                }
                BarButton(selected = tool == Tool.ERASER, size = buttonSize, onClick = { viewModel.selectTool(Tool.ERASER) }) { tint ->
                    EraserIcon(tint, Modifier.size(22.dp))
                }
                BarButton(selected = tool == Tool.LASSO, size = buttonSize, onClick = { viewModel.selectTool(Tool.LASSO) }) { tint ->
                    LassoIcon(tint, Modifier.size(22.dp))
                }

                BarDivider()

                // Takes the space left over, so the bar fits narrow phones.
                BoxWithConstraints(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when (tool) {
                        Tool.ERASER -> if (maxWidth < 150.dp) {
                            Row {
                                BarButton(viewModel.eraserMode == EraserMode.PIXEL, { viewModel.changeEraserMode(EraserMode.PIXEL) }, size = 36.dp) { tint ->
                                    EraserIcon(tint, Modifier.size(18.dp))
                                }
                                BarButton(viewModel.eraserMode == EraserMode.STROKE, { viewModel.changeEraserMode(EraserMode.STROKE) }, size = 36.dp) { tint ->
                                    StrokeEraseIcon(tint, Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextChip("Normal", viewModel.eraserMode == EraserMode.PIXEL) { viewModel.changeEraserMode(EraserMode.PIXEL) }
                                TextChip("Trazo", viewModel.eraserMode == EraserMode.STROKE) { viewModel.changeEraserMode(EraserMode.STROKE) }
                            }
                        }
                        Tool.LASSO -> Text(
                            if (viewModel.selection == null) "Rodea lo que quieras mover" else "Arrastra · esquina para tamaño",
                            fontSize = 12.sp, color = Ui.muted, maxLines = 2
                        )
                        Tool.LASER -> Text("Puntero láser", fontSize = 13.sp, color = Ui.muted, maxLines = 1)
                        Tool.PENCIL -> {
                            val slots = ((maxWidth / 34.dp).toInt() - 1).coerceIn(1, 8)
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                viewModel.recentColors.take(slots).forEach { argb ->
                                    BarSwatch(
                                        color = inkOnPaper(argb, Ui.dark),
                                        selected = viewModel.pencilColorArgb == argb,
                                        onClick = { viewModel.setPencilColor(argb) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                PaletteButton(onClick = { onOpenSheet(Sheet.PALETTE) }, modifier = Modifier.weight(1f).height(44.dp))
                            }
                        }
                    }
                }

                BarDivider()

                BarButton(selected = false, size = buttonSize, enabled = viewModel.canUndo, onClick = { viewModel.undo() }) { tint ->
                    UndoIcon(tint, Modifier.size(22.dp))
                }
                BarButton(selected = false, size = buttonSize, enabled = viewModel.canRedo, onClick = { viewModel.redo() }) { tint ->
                    RedoIcon(tint, Modifier.size(22.dp))
                }
                BarButton(selected = false, size = buttonSize, onClick = { onOpenSheet(Sheet.SETTINGS) }) { tint ->
                    MenuDotsIcon(tint, Modifier.size(20.dp))
                }
            }
        }
    }
}
