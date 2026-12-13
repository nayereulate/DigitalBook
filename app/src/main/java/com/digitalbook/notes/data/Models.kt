package com.digitalbook.notes.data

import androidx.compose.ui.geometry.Offset
import kotlinx.serialization.Serializable

/** LASSO selects ink to move/resize/recolor; LASER draws a trail that fades away on its own. */
enum class Tool { PENCIL, ERASER, LASSO, LASER }

/** Which pointer type is allowed to draw: only the stylus, or the stylus and the finger. */
enum class InputMode { PEN, FINGER }

/** Background pattern printed on every page, like real notebook paper. */
enum class PageStyle { BLANK, LINES, GRID, DOTS, MILLIMETER, STAFF, CORNELL, CALLIGRAPHY }

/** Writing instrument. Each has its own look; the base thickness is scaled per type. */
enum class BrushType(val widthScale: Float) { PENCIL(1f), BRUSH(1.8f), MARKER(3f), HIGHLIGHTER(6f) }

/** Pattern printed on a notebook's cover in the library. */
enum class CoverDesign { PLAIN, STRIPES, DOTS, CHECKS, BAND }

const val DEFAULT_COVER_ARGB = 0xFF3D5A80L

/** PIXEL rubs out only what it passes over; STROKE removes every whole stroke it touches. */
enum class EraserMode { PIXEL, STROKE }

const val DEFAULT_PENCIL_COLOR_ARGB = 0xFF1A1A1AL
const val DEFAULT_PENCIL_WIDTH_PX = 5f
const val DEFAULT_ERASER_WIDTH_PX = 42f

/** A single freehand stroke made of raw touch points. */
data class StrokeData(
    val points: List<Offset>,
    val colorArgb: Long,
    val widthPx: Float,
    val isEraser: Boolean,
    val brush: BrushType = BrushType.PENCIL
)

/** One notebook page: strokes, sticky notes, photos, and an optional bookmark color and title. */
data class Page(
    val strokes: List<StrokeData> = emptyList(),
    val notes: List<PlacedNote> = emptyList(),
    val images: List<PlacedImage> = emptyList(),
    val bookmark: Long = 0L,
    val title: String = ""
)

/** A photo on a page. The bitmap lives in files/images/[fileName]; [aspect] is height / width. */
data class PlacedImage(
    val id: String,
    val fileName: String,
    val left: Float,
    val top: Float,
    val width: Float,
    val aspect: Float
) {
    val height: Float get() = width * aspect
}

/** NOTE: colored paper with writing on it. DRAWING: just the strokes, no background. */
enum class StickerKind { NOTE, DRAWING }

/**
 * A saved, reusable sticker. Its strokes live in their own box of [boxW] x [boxH] units
 * (1000 units = the editor's canvas width), so it can be placed at any size.
 */
data class Sticker(
    val id: String,
    val kind: StickerKind,
    val noteArgb: Long,
    val strokes: List<StrokeData>,
    val boxW: Float,
    val boxH: Float,
    val createdAt: Long
)

/** A sticky note placed on a page, at [left],[top] in page pixels and [width] pixels wide. */
data class PlacedNote(
    val id: String,
    val noteArgb: Long,
    val strokes: List<StrokeData>,
    val boxW: Float,
    val boxH: Float,
    val left: Float,
    val top: Float,
    val width: Float
) {
    val height: Float get() = width * boxH / boxW
}

/** Entry shown in the notebook library: everything except the actual page content. */
data class NotebookMeta(
    val id: String,
    val name: String,
    val createdAt: Long,
    val coverArgb: Long = DEFAULT_COVER_ARGB,
    val coverDesign: CoverDesign = CoverDesign.PLAIN,
    val folder: String = ""
)

@Serializable
data class PointDto(val x: Float, val y: Float)

@Serializable
data class StrokeDto(
    val points: List<PointDto>,
    val colorArgb: Long,
    val widthPx: Float,
    val isEraser: Boolean,
    val brush: String = BrushType.PENCIL.name
)

@Serializable
data class PageDto(
    val strokes: List<StrokeDto> = emptyList(),
    val notes: List<PlacedNoteDto> = emptyList(),
    val images: List<PlacedImageDto> = emptyList(),
    val bookmark: Long = 0L,
    val title: String = ""
)

@Serializable
data class PlacedImageDto(val id: String, val fileName: String, val left: Float, val top: Float, val width: Float, val aspect: Float)

@Serializable
data class PlacedNoteDto(
    val id: String,
    val noteArgb: Long,
    val strokes: List<StrokeDto>,
    val boxW: Float,
    val boxH: Float,
    val left: Float,
    val top: Float,
    val width: Float
)

@Serializable
data class StickerDto(
    val id: String,
    val kind: String,
    val noteArgb: Long,
    val strokes: List<StrokeDto>,
    val boxW: Float,
    val boxH: Float,
    val createdAt: Long
)

@Serializable
data class StickerLibraryDto(val stickers: List<StickerDto> = emptyList(), val seeded: Boolean = false)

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
    val createdAt: Long,
    val coverArgb: Long = DEFAULT_COVER_ARGB,
    val coverDesign: String = CoverDesign.PLAIN.name,
    val folder: String = ""
)

/** The library index: which notebooks exist, which one was open, and global tool preferences. */
@Serializable
data class LibraryDto(
    val notebooks: List<NotebookMetaDto> = emptyList(),
    val lastOpenId: String? = null,
    val pencilColorArgb: Long = DEFAULT_PENCIL_COLOR_ARGB,
    val pencilWidthPx: Float = DEFAULT_PENCIL_WIDTH_PX,
    val eraserWidthPx: Float = DEFAULT_ERASER_WIDTH_PX,
    val inputMode: String = InputMode.PEN.name,
    val eraserMode: String = EraserMode.PIXEL.name,
    val brush: String = BrushType.PENCIL.name,
    val recentColors: List<Long> = emptyList(),
    val folders: List<String> = emptyList(),
    val darkMode: Boolean = false,
    /** Folder (a document-tree URI) where a daily backup is written automatically; null = off. */
    val autoBackupUri: String? = null,
    val lastAutoBackup: Long = 0L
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

fun StrokeData.toDto() = StrokeDto(points.map { PointDto(it.x, it.y) }, colorArgb, widthPx, isEraser, brush.name)
fun StrokeDto.toStroke() = StrokeData(
    points.map { Offset(it.x, it.y) }, colorArgb, widthPx, isEraser,
    runCatching { BrushType.valueOf(brush) }.getOrDefault(BrushType.PENCIL)
)
fun NotebookMetaDto.toMeta() = NotebookMeta(
    id, name, createdAt, coverArgb,
    runCatching { CoverDesign.valueOf(coverDesign) }.getOrDefault(CoverDesign.PLAIN),
    folder
)
fun NotebookMeta.toDto() = NotebookMetaDto(id, name, createdAt, coverArgb, coverDesign.name, folder)
fun Page.toDto() = PageDto(strokes.map { it.toDto() }, notes.map { it.toDto() }, images.map { it.toDto() }, bookmark, title)
fun PageDto.toPage() = Page(strokes.map { it.toStroke() }, notes.map { it.toNote() }, images.map { it.toImage() }, bookmark, title)
fun PlacedImage.toDto() = PlacedImageDto(id, fileName, left, top, width, aspect)
fun PlacedImageDto.toImage() = PlacedImage(id, fileName, left, top, width, aspect)
fun PlacedNote.toDto() = PlacedNoteDto(id, noteArgb, strokes.map { it.toDto() }, boxW, boxH, left, top, width)
fun PlacedNoteDto.toNote() = PlacedNote(id, noteArgb, strokes.map { it.toStroke() }, boxW, boxH, left, top, width)
fun Sticker.toDto() = StickerDto(id, kind.name, noteArgb, strokes.map { it.toDto() }, boxW, boxH, createdAt)
fun StickerDto.toSticker() = Sticker(
    id, runCatching { StickerKind.valueOf(kind) }.getOrDefault(StickerKind.DRAWING),
    noteArgb, strokes.map { it.toStroke() }, boxW, boxH, createdAt
)
