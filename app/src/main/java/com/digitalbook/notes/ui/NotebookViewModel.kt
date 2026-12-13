package com.digitalbook.notes.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalbook.notes.data.Backup
import com.digitalbook.notes.data.BrushType
import com.digitalbook.notes.data.CoverDesign
import com.digitalbook.notes.data.DEFAULT_ERASER_WIDTH_PX
import com.digitalbook.notes.data.DEFAULT_PENCIL_COLOR_ARGB
import com.digitalbook.notes.data.DEFAULT_PENCIL_WIDTH_PX
import com.digitalbook.notes.data.EraserMode
import com.digitalbook.notes.data.ImageStore
import com.digitalbook.notes.data.InputMode
import com.digitalbook.notes.data.LibraryDto
import com.digitalbook.notes.data.LibraryRepository
import com.digitalbook.notes.data.NotebookContentDto
import com.digitalbook.notes.data.NotebookMeta
import com.digitalbook.notes.data.Page
import com.digitalbook.notes.data.PageStyle
import com.digitalbook.notes.data.PlacedImage
import com.digitalbook.notes.data.PlacedNote
import com.digitalbook.notes.data.Sticker
import com.digitalbook.notes.data.StickerKind
import com.digitalbook.notes.data.StickerLibraryDto
import com.digitalbook.notes.data.StrokeData
import com.digitalbook.notes.data.Tool
import com.digitalbook.notes.data.toDto
import com.digitalbook.notes.data.toMeta
import com.digitalbook.notes.data.toPage
import com.digitalbook.notes.data.toSticker
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** A page of the open notebook, observable by the UI. */
class PageState(page: Page = Page()) {
    val strokes = mutableStateListOf<StrokeData>().apply { addAll(page.strokes) }
    val notes = mutableStateListOf<PlacedNote>().apply { addAll(page.notes) }
    val images = mutableStateListOf<PlacedImage>().apply { addAll(page.images) }
    var bookmark by mutableStateOf(page.bookmark)
    var title by mutableStateOf(page.title)

    /** The page's content (what undo/redo restores). */
    fun snapshot() = Page(strokes.toList(), notes.toList(), images.toList())

    fun restore(p: Page) {
        strokes.clear(); strokes.addAll(p.strokes)
        notes.clear(); notes.addAll(p.notes)
        images.clear(); images.addAll(p.images)
    }

    fun toPage() = Page(strokes.toList(), notes.toList(), images.toList(), bookmark, title)

    val isEmpty: Boolean get() = strokes.isEmpty() && notes.isEmpty() && images.isEmpty()
}

/** What the lasso picked on the current page (indices into its lists), and the box around it. */
data class Selection(val strokes: List<Int>, val notes: List<Int>, val images: List<Int>, val bounds: Rect)

/** Something waiting to be positioned on the page: a sticker or a photo. */
sealed interface Placement {
    val aspect: Float
    data class StickerItem(val sticker: Sticker) : Placement {
        override val aspect get() = sticker.boxH / sticker.boxW
    }
    data class ImageItem(val fileName: String, override val aspect: Float) : Placement
}

class NotebookViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LibraryRepository(application)

    init {
        ImageStore.init(application)
    }

    val pages = mutableStateListOf<PageState>()

    var currentPageIndex by mutableStateOf(0)
        private set

    val currentPage: PageState get() = pages[currentPageIndex.coerceIn(0, pages.lastIndex)]

    /** Saved stickers, newest first. */
    val stickers = mutableStateListOf<Sticker>()

    var placing by mutableStateOf<Placement?>(null)
        private set

    var currentTool by mutableStateOf(Tool.PENCIL)
        private set
    var libraryVisible by mutableStateOf(false)
        private set
    var pagesVisible by mutableStateOf(false)
        private set
    var inputMode by mutableStateOf(InputMode.PEN)
        private set
    var pencilColorArgb by mutableStateOf(DEFAULT_PENCIL_COLOR_ARGB)
        private set
    var pencilWidthPx by mutableStateOf(DEFAULT_PENCIL_WIDTH_PX)
        private set
    var eraserWidthPx by mutableStateOf(DEFAULT_ERASER_WIDTH_PX)
        private set
    var pageStyle by mutableStateOf(PageStyle.BLANK)
        private set
    var eraserMode by mutableStateOf(EraserMode.PIXEL)
        private set
    var brush by mutableStateOf(BrushType.PENCIL)
        private set
    var darkMode by mutableStateOf(false)
        private set

    /** Colors shown in the quick bar, most recently picked first. */
    val recentColors = mutableStateListOf<Long>()

    val notebooks = mutableStateListOf<NotebookMeta>()
    val folders = mutableStateListOf<String>()
    var currentNotebookId by mutableStateOf("")
        private set

    var autoBackupUri by mutableStateOf<String?>(null)
        private set
    private var lastAutoBackup = 0L

    // --- Geometry tools (not saved: they're placed fresh each time) ---
    var rulerSize by mutableStateOf<RulerSize?>(null)
        private set
    var rulerCenter by mutableStateOf(Offset.Zero)
    var rulerAngle by mutableStateOf(0f)
    var compassVisible by mutableStateOf(false)
        private set
    var compassCenter by mutableStateOf(Offset.Zero)
    var compassRadius by mutableStateOf(200f)
    var compassAngle by mutableStateOf(0f)

    fun showRuler(size: RulerSize?, screenCenter: Offset) {
        if (rulerSize == null && size != null) {
            rulerCenter = screenCenter
            rulerAngle = 0f
        }
        rulerSize = size
    }

    fun showCompass(visible: Boolean, screenCenter: Offset, initialRadius: Float = compassRadius) {
        if (visible && !compassVisible) {
            compassCenter = screenCenter
            compassAngle = 0f
            compassRadius = initialRadius
        }
        compassVisible = visible
    }

    private fun loadAll() {
        val library = repository.loadLibrary()
        notebooks.clear()
        notebooks.addAll(library.notebooks.map { it.toMeta() })
        folders.clear()
        folders.addAll(library.folders)
        brush = runCatching { BrushType.valueOf(library.brush) }.getOrDefault(BrushType.PENCIL)
        recentColors.clear()
        recentColors.addAll(library.recentColors.ifEmpty { DEFAULT_RECENT_COLORS })
        pencilColorArgb = library.pencilColorArgb
        pencilWidthPx = library.pencilWidthPx
        eraserWidthPx = library.eraserWidthPx
        eraserMode = runCatching { EraserMode.valueOf(library.eraserMode) }.getOrDefault(EraserMode.PIXEL)
        inputMode = runCatching { InputMode.valueOf(library.inputMode) }.getOrDefault(InputMode.PEN)
        darkMode = library.darkMode
        Ui.dark = darkMode
        autoBackupUri = library.autoBackupUri
        lastAutoBackup = library.lastAutoBackup
        val openId = library.lastOpenId?.takeIf { id -> notebooks.any { it.id == id } } ?: notebooks.first().id
        currentNotebookId = openId
        loadNotebookInto(openId)

        val stickerLibrary = repository.loadStickers()
        stickers.clear()
        stickers.addAll(stickerLibrary.stickers.map { it.toSticker() }.sortedByDescending { it.createdAt })
        if (!stickerLibrary.seeded) {
            stickers.addAll(StickerPack.create().filter { s -> stickers.none { it.id == s.id } })
            persistStickers()
        }
    }

    private fun loadNotebookInto(id: String) {
        val content = repository.loadNotebookContent(id)
        pages.clear()
        content.pages.map { it.toPage() }.ifEmpty { listOf(Page()) }.forEach { pages.add(PageState(it)) }
        pageStyle = runCatching { PageStyle.valueOf(content.pageStyle) }.getOrDefault(PageStyle.BLANK)
        currentPageIndex = 0
        undoStack.clear()
        redoStack.clear()
        selection = null
    }

    // --- Undo / redo ------------------------------------------------------------------------

    private class Edit(val page: PageState, val before: Page, val after: Page)

    private val undoStack = mutableStateListOf<Edit>()
    private val redoStack = mutableStateListOf<Edit>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Records that [page] changed from [before] to its current content. */
    private fun record(page: PageState, before: Page) {
        undoStack.add(Edit(page, before, page.snapshot()))
        if (undoStack.size > 200) undoStack.removeAt(0)
        redoStack.clear()
        scheduleContentSave()
    }

    fun undo() {
        val edit = undoStack.removeLastOrNull() ?: return
        selection = null
        edit.page.restore(edit.before)
        redoStack.add(edit)
        showPageOf(edit.page)
        scheduleContentSave()
    }

    fun redo() {
        val edit = redoStack.removeLastOrNull() ?: return
        selection = null
        edit.page.restore(edit.after)
        undoStack.add(edit)
        showPageOf(edit.page)
        scheduleContentSave()
    }

    private fun showPageOf(page: PageState) {
        val i = pages.indexOf(page)
        if (i >= 0) currentPageIndex = i
    }

    // --- Drawing ----------------------------------------------------------------------------

    fun commitStroke(pageIndex: Int, points: List<Offset>, tool: Tool) {
        if (points.isEmpty()) return
        val page = pages.getOrNull(pageIndex) ?: return
        val before = page.snapshot()
        page.strokes.add(
            StrokeData(
                points = points,
                colorArgb = pencilColorArgb,
                widthPx = if (tool == Tool.ERASER) eraserWidthPx else pencilWidthPx * brush.widthScale,
                isEraser = tool == Tool.ERASER,
                brush = brush
            )
        )
        record(page, before)
    }

    private var eraseBefore: Page? = null
    private var erasePage: PageState? = null

    /** Groups everything one stroke-eraser gesture removes into a single undo step. */
    fun beginStrokeErase(pageIndex: Int) {
        val page = pages.getOrNull(pageIndex) ?: return
        erasePage = page
        eraseBefore = page.snapshot()
    }

    fun endStrokeErase() {
        val page = erasePage ?: return
        val before = eraseBefore ?: return
        erasePage = null
        eraseBefore = null
        if (before != page.snapshot()) record(page, before)
    }

    /** Stroke eraser: removes every stroke, note and photo the eraser touches between [from] and [to]. */
    fun eraseStrokesAlong(pageIndex: Int, from: Offset, to: Offset) {
        val page = pages.getOrNull(pageIndex) ?: return
        val radius = eraserWidthPx / 2f
        page.strokes.removeAll { !it.isEraser && strokeTouchesSegment(it, from, to, radius + it.widthPx / 2f) }
        page.notes.removeAll { n -> segmentHitsRect(from, to, Rect(n.left, n.top, n.left + n.width, n.top + n.height).inflate(radius)) }
        page.images.removeAll { im -> segmentHitsRect(from, to, Rect(im.left, im.top, im.left + im.width, im.top + im.height).inflate(radius)) }
    }

    // --- Page navigation and management ------------------------------------------------------

    fun goToNextPage() {
        if (currentPageIndex == pages.lastIndex) pages.add(PageState())
        currentPageIndex++
        selection = null
        scheduleContentSave()
    }

    fun goToPreviousPage() {
        if (currentPageIndex > 0) currentPageIndex--
        selection = null
    }

    fun goToPage(index: Int) {
        currentPageIndex = index.coerceIn(0, pages.lastIndex)
        selection = null
        pagesVisible = false
    }

    fun openPages() { pagesVisible = true }
    fun closePages() { pagesVisible = false }

    fun addPageAtEnd() {
        pages.add(PageState())
        goToPage(pages.lastIndex)
        scheduleContentSave()
    }

    fun duplicatePage(index: Int) {
        val src = pages.getOrNull(index) ?: return
        pages.add(index + 1, PageState(src.toPage().copy(title = if (src.title.isBlank()) "" else src.title + " (copia)")))
        if (currentPageIndex > index) currentPageIndex++
        scheduleContentSave()
    }

    fun deletePage(index: Int) {
        val page = pages.getOrNull(index) ?: return
        if (pages.size == 1) {
            val before = page.snapshot()
            page.restore(Page())
            page.bookmark = 0L
            page.title = ""
            record(page, before)
            return
        }
        pages.removeAt(index)
        undoStack.removeAll { it.page === page }
        redoStack.removeAll { it.page === page }
        if (currentPageIndex >= pages.size || currentPageIndex > index) currentPageIndex = (currentPageIndex - 1).coerceAtLeast(0)
        selection = null
        scheduleContentSave()
    }

    fun movePage(from: Int, to: Int) {
        if (from !in pages.indices || to !in pages.indices || from == to) return
        val current = pages[currentPageIndex]
        val page = pages.removeAt(from)
        pages.add(to, page)
        currentPageIndex = pages.indexOf(current)
        scheduleContentSave()
    }

    fun setBookmark(index: Int, argb: Long) {
        pages.getOrNull(index)?.bookmark = argb
        scheduleContentSave()
    }

    fun setPageTitle(index: Int, title: String) {
        pages.getOrNull(index)?.title = title.take(40)
        scheduleContentSave()
    }

    // --- Tools and preferences ---------------------------------------------------------------

    fun openLibrary() { libraryVisible = true }
    fun closeLibrary() { libraryVisible = false }

    fun selectTool(tool: Tool) {
        currentTool = tool
        if (tool != Tool.LASSO) selection = null
    }

    fun changeInputMode(mode: InputMode) {
        inputMode = mode
        scheduleLibrarySave()
    }

    fun selectBrush(type: BrushType) {
        brush = type
        currentTool = Tool.PENCIL
        selection = null
        scheduleLibrarySave()
    }

    fun setPencilColor(argb: Long) {
        pencilColorArgb = argb
        if (argb !in recentColors) {
            recentColors.add(0, argb)
            while (recentColors.size > 8) recentColors.removeAt(recentColors.lastIndex)
        }
        // With a selection, picking a color recolors it instead of switching tools.
        if (selection != null) recolorSelection(argb) else currentTool = Tool.PENCIL
        scheduleLibrarySave()
    }

    fun setPencilWidth(px: Float) {
        pencilWidthPx = px
        scheduleLibrarySave()
    }

    fun setEraserWidth(px: Float) {
        eraserWidthPx = px
        scheduleLibrarySave()
    }

    fun changeEraserMode(mode: EraserMode) {
        eraserMode = mode
        scheduleLibrarySave()
    }

    fun changePageStyle(style: PageStyle) {
        pageStyle = style
        scheduleContentSave()
    }

    fun toggleDarkMode() {
        darkMode = !darkMode
        Ui.dark = darkMode
        scheduleLibrarySave()
    }

    // --- Lasso selection ----------------------------------------------------------------------

    var selection by mutableStateOf<Selection?>(null)
        private set

    /** Selects what the closed lasso [polygon] surrounds on the current page. */
    fun selectInLasso(polygon: List<Offset>) {
        if (polygon.size < 3) { selection = null; return }
        val page = currentPage
        val strokeIdx = page.strokes.indices.filter { i ->
            val pts = page.strokes[i].points
            pts.isNotEmpty() && pts.count { pointInPolygon(it, polygon) } >= pts.size * 0.6f
        }
        val noteIdx = page.notes.indices.filter { i ->
            val n = page.notes[i]
            pointInPolygon(Offset(n.left + n.width / 2f, n.top + n.height / 2f), polygon)
        }
        val imageIdx = page.images.indices.filter { i ->
            val im = page.images[i]
            pointInPolygon(Offset(im.left + im.width / 2f, im.top + im.height / 2f), polygon)
        }
        selection = if (strokeIdx.isEmpty() && noteIdx.isEmpty() && imageIdx.isEmpty()) null
        else Selection(strokeIdx, noteIdx, imageIdx, boundsOf(page, strokeIdx, noteIdx, imageIdx))
    }

    fun clearSelection() { selection = null }

    private fun boundsOf(page: PageState, s: List<Int>, n: List<Int>, im: List<Int>): Rect {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        s.forEach { i ->
            val st = page.strokes[i]
            val half = st.widthPx / 2f
            st.points.forEach { p -> l = minOf(l, p.x - half); t = minOf(t, p.y - half); r = maxOf(r, p.x + half); b = maxOf(b, p.y + half) }
        }
        n.forEach { i -> val x = page.notes[i]; l = minOf(l, x.left); t = minOf(t, x.top); r = maxOf(r, x.left + x.width); b = maxOf(b, x.top + x.height) }
        im.forEach { i -> val x = page.images[i]; l = minOf(l, x.left); t = minOf(t, x.top); r = maxOf(r, x.left + x.width); b = maxOf(b, x.top + x.height) }
        return Rect(l, t, r, b)
    }

    private var dragBefore: Page? = null
    private var dragStrokes: List<StrokeData> = emptyList()
    private var dragNotes: List<PlacedNote> = emptyList()
    private var dragImages: List<PlacedImage> = emptyList()
    private var dragBounds = Rect.Zero

    fun beginSelectionDrag() {
        val sel = selection ?: return
        val page = currentPage
        dragBefore = page.snapshot()
        dragStrokes = sel.strokes.map { page.strokes[it] }
        dragNotes = sel.notes.map { page.notes[it] }
        dragImages = sel.images.map { page.images[it] }
        dragBounds = sel.bounds
    }

    /** Moves the selection by [translation] and scales it by [scale] around its top-left corner (both cumulative). */
    fun updateSelectionDrag(translation: Offset, scale: Float) {
        val sel = selection ?: return
        if (dragBefore == null) return
        val page = currentPage
        val pivot = dragBounds.topLeft
        fun map(p: Offset) = pivot + (p - pivot) * scale + translation
        sel.strokes.forEachIndexed { k, i ->
            val s = dragStrokes[k]
            page.strokes[i] = s.copy(points = s.points.map(::map), widthPx = s.widthPx * if (s.isEraser) 1f else scale)
        }
        sel.notes.forEachIndexed { k, i ->
            val n = dragNotes[k]
            val tl = map(Offset(n.left, n.top))
            page.notes[i] = n.copy(left = tl.x, top = tl.y, width = n.width * scale)
        }
        sel.images.forEachIndexed { k, i ->
            val im = dragImages[k]
            val tl = map(Offset(im.left, im.top))
            page.images[i] = im.copy(left = tl.x, top = tl.y, width = im.width * scale)
        }
        selection = sel.copy(
            bounds = Rect(map(dragBounds.topLeft), map(dragBounds.bottomRight))
        )
    }

    fun endSelectionDrag() {
        val before = dragBefore ?: return
        dragBefore = null
        if (before != currentPage.snapshot()) record(currentPage, before)
    }

    fun recolorSelection(argb: Long) {
        val sel = selection ?: return
        val page = currentPage
        val before = page.snapshot()
        sel.strokes.forEach { i -> val s = page.strokes[i]; if (!s.isEraser) page.strokes[i] = s.copy(colorArgb = argb) }
        record(page, before)
    }

    fun deleteSelection() {
        val sel = selection ?: return
        val page = currentPage
        val before = page.snapshot()
        sel.strokes.sortedDescending().forEach { page.strokes.removeAt(it) }
        sel.notes.sortedDescending().forEach { page.notes.removeAt(it) }
        sel.images.sortedDescending().forEach { page.images.removeAt(it) }
        selection = null
        record(page, before)
    }

    /** Copies the selection, a little offset; the copy becomes the selection. */
    fun duplicateSelection() {
        val sel = selection ?: return
        val page = currentPage
        val before = page.snapshot()
        val d = Offset(36f, 36f)
        val s0 = page.strokes.size
        val n0 = page.notes.size
        val i0 = page.images.size
        sel.strokes.forEach { i -> val s = page.strokes[i]; page.strokes.add(s.copy(points = s.points.map { it + d })) }
        sel.notes.forEach { i -> val n = page.notes[i]; page.notes.add(n.copy(id = UUID.randomUUID().toString(), left = n.left + d.x, top = n.top + d.y)) }
        sel.images.forEach { i -> val im = page.images[i]; page.images.add(im.copy(id = UUID.randomUUID().toString(), left = im.left + d.x, top = im.top + d.y)) }
        selection = Selection(
            (s0 until page.strokes.size).toList(), (n0 until page.notes.size).toList(), (i0 until page.images.size).toList(),
            sel.bounds.translate(d)
        )
        record(page, before)
    }

    /** Saves the selected ink as a reusable drawing sticker. [pageWidthPx] maps to 1000 sticker units. */
    fun selectionToSticker(pageWidthPx: Float): Boolean {
        val sel = selection ?: return false
        val page = currentPage
        val inkStrokes = sel.strokes.map { page.strokes[it] }.filter { !it.isEraser }
        if (inkStrokes.isEmpty()) return false
        val k = 1000f / pageWidthPx
        val pad = 16f
        val origin = sel.bounds.topLeft - Offset(pad, pad)
        val strokes = inkStrokes.map { s -> s.copy(points = s.points.map { (it - origin) * k }, widthPx = s.widthPx * k) }
        saveSticker(StickerKind.DRAWING, 0xFFFFFFFFL, strokes, (sel.bounds.width + 2 * pad) * k, (sel.bounds.height + 2 * pad) * k)
        return true
    }

    // --- Stickers and photos -----------------------------------------------------------------

    fun saveSticker(kind: StickerKind, noteArgb: Long, strokes: List<StrokeData>, boxW: Float, boxH: Float): Sticker {
        val sticker = Sticker(UUID.randomUUID().toString(), kind, noteArgb, strokes, boxW, boxH, System.currentTimeMillis())
        stickers.add(0, sticker)
        persistStickers()
        return sticker
    }

    fun deleteSticker(id: String) {
        stickers.removeAll { it.id == id }
        persistStickers()
    }

    private fun persistStickers() {
        val snapshot = StickerLibraryDto(stickers.map { it.toDto() }, seeded = true)
        viewModelScope.launch(Dispatchers.IO) { repository.saveStickers(snapshot) }
    }

    fun startPlacing(sticker: Sticker) {
        placing = Placement.StickerItem(sticker)
    }

    /** Imports the photo and lets the user position it. */
    fun importPhoto(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { ImageStore.import(uri) } ?: return@launch
            placing = Placement.ImageItem(result.first, result.second)
        }
    }

    fun cancelPlacing() {
        placing = null
    }

    /** Puts what's being placed onto the current page, [width] page pixels wide at [left],[top]. */
    fun confirmPlacing(left: Float, top: Float, width: Float) {
        val item = placing ?: return
        placing = null
        val page = currentPage
        val before = page.snapshot()
        when (item) {
            is Placement.ImageItem -> page.images.add(
                PlacedImage(UUID.randomUUID().toString(), item.fileName, left, top, width, item.aspect)
            )
            is Placement.StickerItem -> {
                val sticker = item.sticker
                when (sticker.kind) {
                    StickerKind.NOTE -> page.notes.add(
                        PlacedNote(UUID.randomUUID().toString(), sticker.noteArgb, sticker.strokes, sticker.boxW, sticker.boxH, left, top, width)
                    )
                    StickerKind.DRAWING -> {
                        // Drawings become ordinary ink, so they can be erased or extended like anything else.
                        val scale = width / sticker.boxW
                        page.strokes.addAll(sticker.strokes.map { s ->
                            s.copy(points = s.points.map { Offset(left + it.x * scale, top + it.y * scale) }, widthPx = s.widthPx * scale)
                        })
                    }
                }
            }
        }
        record(page, before)
    }

    // --- Notebooks and folders ----------------------------------------------------------------

    fun switchNotebook(id: String) {
        if (id == currentNotebookId) {
            libraryVisible = false
            return
        }
        saveContentNow()
        currentNotebookId = id
        loadNotebookInto(id)
        saveLibraryIndexNow()
        libraryVisible = false
    }

    /** Creates a notebook with a random cover in [folder], opens it, and returns its id (the library stays open). */
    fun createNotebook(folder: String = ""): String {
        saveContentNow()
        val id = UUID.randomUUID().toString()
        repository.saveNotebookContent(id, NotebookContentDto())
        notebooks.add(
            NotebookMeta(
                id, "Cuaderno ${notebooks.size + 1}", System.currentTimeMillis(),
                coverArgb = COVER_COLORS.random(),
                coverDesign = CoverDesign.entries.random(),
                folder = folder
            )
        )
        currentNotebookId = id
        loadNotebookInto(id)
        saveLibraryIndexNow()
        return id
    }

    fun updateNotebook(id: String, name: String, coverArgb: Long, design: CoverDesign, folder: String) {
        val i = notebooks.indexOfFirst { it.id == id }
        if (i < 0) return
        notebooks[i] = notebooks[i].copy(
            name = name.trim().ifEmpty { notebooks[i].name },
            coverArgb = coverArgb,
            coverDesign = design,
            folder = folder
        )
        saveLibraryIndexNow()
    }

    fun deleteNotebook(id: String) {
        if (notebooks.size <= 1) return
        repository.deleteNotebookContent(id)
        notebooks.removeAll { it.id == id }
        if (currentNotebookId == id) {
            val next = notebooks.first().id
            currentNotebookId = next
            loadNotebookInto(next)
        }
        saveLibraryIndexNow()
    }

    fun addFolder(name: String): String? {
        val clean = name.trim().take(24)
        if (clean.isEmpty() || clean in folders) return null
        folders.add(clean)
        saveLibraryIndexNow()
        return clean
    }

    /** Removes the folder; its notebooks stay, just without a folder. */
    fun deleteFolder(name: String) {
        folders.remove(name)
        notebooks.indices.forEach { i -> if (notebooks[i].folder == name) notebooks[i] = notebooks[i].copy(folder = "") }
        saveLibraryIndexNow()
    }

    // --- Export and backup ---------------------------------------------------------------------

    fun pagesForExport(): List<Page> = pages.map { it.toPage() }

    val currentNotebookName: String get() = notebooks.firstOrNull { it.id == currentNotebookId }?.name ?: "Cuaderno"

    fun exportBackup(uri: Uri, onDone: (Boolean) -> Unit) {
        saveNow()
        val context = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { Backup.write(context, it) } != null }.getOrDefault(false)
            }
            onDone(ok)
        }
    }

    fun restoreBackup(uri: Uri, onDone: (Boolean) -> Unit) {
        val context = getApplication<Application>()
        contentSaveJob?.cancel()
        librarySaveJob?.cancel()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { Backup.restore(context, it) } ?: false }.getOrDefault(false)
            }
            if (ok) {
                ImageStore.clearCache()
                loadAll()
            }
            onDone(ok)
        }
    }

    fun setAutoBackupFolder(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        autoBackupUri = uri.toString()
        lastAutoBackup = 0L
        saveLibraryIndexNow()
        maybeAutoBackup()
    }

    fun disableAutoBackup() {
        autoBackupUri = null
        saveLibraryIndexNow()
    }

    /** Writes the automatic backup if it's on and the last one is more than a day old. */
    fun maybeAutoBackup() {
        val uri = autoBackupUri ?: return
        if (System.currentTimeMillis() - lastAutoBackup < 24L * 60 * 60 * 1000) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { Backup.writeToFolder(context, Uri.parse(uri)) }
            if (ok) {
                lastAutoBackup = System.currentTimeMillis()
                scheduleLibrarySave()
            }
        }
    }

    val lastAutoBackupMillis: Long get() = lastAutoBackup

    // --- Geometry helpers ----------------------------------------------------------------------

    private fun segmentHitsRect(a: Offset, b: Offset, rect: Rect): Boolean {
        val steps = ((b - a).getDistance() / 8f).toInt().coerceAtLeast(1)
        for (s in 0..steps) if (rect.contains(a + (b - a) * (s / steps.toFloat()))) return true
        return false
    }

    private fun pointInPolygon(p: Offset, poly: List<Offset>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }

    private fun strokeTouchesSegment(stroke: StrokeData, a: Offset, b: Offset, reach: Float): Boolean {
        val pts = stroke.points
        if (pts.size == 1) return segmentDistance(pts[0], pts[0], a, b) <= reach
        for (i in 1 until pts.size) {
            if (segmentDistance(pts[i - 1], pts[i], a, b) <= reach) return true
        }
        return false
    }

    /** Shortest distance between segments p1-p2 and q1-q2 (endpoint projections; good enough at touch scale). */
    private fun segmentDistance(p1: Offset, p2: Offset, q1: Offset, q2: Offset): Float = minOf(
        pointToSegment(p1, q1, q2), pointToSegment(p2, q1, q2),
        pointToSegment(q1, p1, p2), pointToSegment(q2, p1, p2)
    )

    private fun pointToSegment(p: Offset, a: Offset, b: Offset): Float {
        val ab = b - a
        val len2 = ab.x * ab.x + ab.y * ab.y
        if (len2 == 0f) return (p - a).getDistance()
        val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len2).coerceIn(0f, 1f)
        return (p - (a + ab * t)).getDistance()
    }

    // --- Saving --------------------------------------------------------------------------------

    private var contentSaveJob: Job? = null
    private var librarySaveJob: Job? = null

    private fun currentContent() = NotebookContentDto(
        pages = pages.map { it.toPage().toDto() },
        pageStyle = pageStyle.name
    )

    private fun currentLibraryDto() = LibraryDto(
        notebooks = notebooks.map { it.toDto() },
        lastOpenId = currentNotebookId,
        pencilColorArgb = pencilColorArgb,
        pencilWidthPx = pencilWidthPx,
        eraserWidthPx = eraserWidthPx,
        inputMode = inputMode.name,
        eraserMode = eraserMode.name,
        brush = brush.name,
        recentColors = recentColors.toList(),
        folders = folders.toList(),
        darkMode = darkMode,
        autoBackupUri = autoBackupUri,
        lastAutoBackup = lastAutoBackup
    )

    private fun scheduleContentSave() {
        contentSaveJob?.cancel()
        val id = currentNotebookId
        contentSaveJob = viewModelScope.launch {
            delay(400)
            val snapshot = currentContent()
            withContext(Dispatchers.IO) { repository.saveNotebookContent(id, snapshot) }
        }
    }

    private fun scheduleLibrarySave() {
        librarySaveJob?.cancel()
        librarySaveJob = viewModelScope.launch {
            delay(400)
            val snapshot = currentLibraryDto()
            withContext(Dispatchers.IO) { repository.saveLibrary(snapshot) }
        }
    }

    private fun saveContentNow() {
        contentSaveJob?.cancel()
        val id = currentNotebookId
        val snapshot = currentContent()
        runBlocking(Dispatchers.IO) { repository.saveNotebookContent(id, snapshot) }
    }

    private fun saveLibraryIndexNow() {
        librarySaveJob?.cancel()
        val snapshot = currentLibraryDto()
        runBlocking(Dispatchers.IO) { repository.saveLibrary(snapshot) }
    }

    /** Best-effort synchronous save, meant for Activity.onPause. */
    fun saveNow() {
        saveContentNow()
        saveLibraryIndexNow()
    }

    // Last, so every property above is initialized before the data is loaded.
    init {
        loadAll()
    }
}

private val DEFAULT_RECENT_COLORS = listOf(0xFF1A1A1AL, 0xFFD32F2FL, 0xFF1565C0L, 0xFF2E7D32L, 0xFFEF6C00L, 0xFF6A1B9AL)
