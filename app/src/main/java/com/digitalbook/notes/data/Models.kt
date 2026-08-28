package com.digitalbook.notes.data

import androidx.compose.ui.geometry.Offset
import kotlinx.serialization.Serializable

enum class Tool { PENCIL, ERASER }

/** Which pointer type is allowed to draw: only the stylus, or the stylus and the finger. */
enum class InputMode { PEN, FINGER }

/** Background pattern printed on every page, like real notebook paper. */
enum class PageStyle { BLANK, LINES, GRID, DOTS }

const val DEFAULT_PENCIL_COLOR_ARGB = 0xFF1A1A1AL
const val DEFAULT_PENCIL_WIDTH_PX = 5f
const val DEFAULT_ERASER_WIDTH_PX = 42f

/** A single freehand stroke made of raw touch points. */
data class StrokeData(
    val points: List<Offset>,
    val colorArgb: Long,
    val widthPx: Float,
    val isEraser: Boolean
)

/** One notebook page: an ordered list of strokes. */
data class Page(
    val strokes: List<StrokeData> = emptyList()
)

/** Entry shown in the notebook library: everything except the actual page content. */
data class NotebookMeta(
    val id: String,
    val name: String,
    val createdAt: Long
)

@Serializable
data class PointDto(val x: Float, val y: Float)

@Serializable
data class StrokeDto(
    val points: List<PointDto>,
    val colorArgb: Long,
    val widthPx: Float,
    val isEraser: Boolean
)

@Serializable
data class PageDto(val strokes: List<StrokeDto> = emptyList())

/** The pages + paper style of a single notebook, stored in its own file. */
@Serializable
data class NotebookContentDto(
    val pages: List<PageDto> = emptyList(),
    val pageStyle: String = PageStyle.BLANK.name
)

@Serializable
data class NotebookMetaDto(
    val id: String,
    val name: String,
    val createdAt: Long
)

/** The library index: which notebooks exist, which one was open, and global tool preferences. */
@Serializable
data class LibraryDto(
    val notebooks: List<NotebookMetaDto> = emptyList(),
    val lastOpenId: String? = null,
    val pencilColorArgb: Long = DEFAULT_PENCIL_COLOR_ARGB,
    val pencilWidthPx: Float = DEFAULT_PENCIL_WIDTH_PX,
    val eraserWidthPx: Float = DEFAULT_ERASER_WIDTH_PX
)

/** Old single-notebook file format, kept only to migrate a user's existing notes once. */
@Serializable
data class LegacyNotebookDto(
    val pages: List<PageDto> = emptyList(),
    val pencilColorArgb: Long = DEFAULT_PENCIL_COLOR_ARGB,
    val pencilWidthPx: Float = DEFAULT_PENCIL_WIDTH_PX,
    val eraserWidthPx: Float = DEFAULT_ERASER_WIDTH_PX,
    val pageStyle: String = PageStyle.BLANK.name
)

fun StrokeData.toDto() = StrokeDto(points.map { PointDto(it.x, it.y) }, colorArgb, widthPx, isEraser)
fun StrokeDto.toStroke() = StrokeData(points.map { Offset(it.x, it.y) }, colorArgb, widthPx, isEraser)
fun Page.toDto() = PageDto(strokes.map { it.toDto() })
fun PageDto.toPage() = Page(strokes.map { it.toStroke() })
