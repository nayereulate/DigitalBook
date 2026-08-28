package com.digitalbook.notes.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalbook.notes.data.DEFAULT_ERASER_WIDTH_PX
import com.digitalbook.notes.data.DEFAULT_PENCIL_COLOR_ARGB
import com.digitalbook.notes.data.DEFAULT_PENCIL_WIDTH_PX
import com.digitalbook.notes.data.InputMode
import com.digitalbook.notes.data.LibraryDto
import com.digitalbook.notes.data.LibraryRepository
import com.digitalbook.notes.data.NotebookContentDto
import com.digitalbook.notes.data.NotebookMeta
import com.digitalbook.notes.data.NotebookMetaDto
import com.digitalbook.notes.data.Page
import com.digitalbook.notes.data.PageStyle
import com.digitalbook.notes.data.StrokeData
import com.digitalbook.notes.data.Tool
import com.digitalbook.notes.data.toDto
import com.digitalbook.notes.data.toPage
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class NotebookViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LibraryRepository(application)

    /** Each page is its own observable list of strokes, for the currently open notebook. */
    val pages = mutableStateListOf<SnapshotStateList<StrokeData>>()

    var currentPageIndex by mutableStateOf(0)
        private set

    var currentTool by mutableStateOf(Tool.PENCIL)
        private set

    var toolbarVisible by mutableStateOf(false)
        private set

    var libraryVisible by mutableStateOf(false)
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

    /** All notebooks in the library, for the notebook picker. */
    val notebooks = mutableStateListOf<NotebookMeta>()

    var currentNotebookId by mutableStateOf("")
        private set

    init {
        val library = repository.loadLibrary()
        notebooks.addAll(library.notebooks.map { NotebookMeta(it.id, it.name, it.createdAt) })
        pencilColorArgb = library.pencilColorArgb
        pencilWidthPx = library.pencilWidthPx
        eraserWidthPx = library.eraserWidthPx
        val openId = library.lastOpenId?.takeIf { id -> notebooks.any { it.id == id } } ?: notebooks.first().id
        currentNotebookId = openId
        loadNotebookInto(openId)
    }

    private fun loadNotebookInto(id: String) {
        val content = repository.loadNotebookContent(id)
        pages.clear()
        val loadedPages = content.pages.map { it.toPage() }.ifEmpty { listOf(Page()) }
        loadedPages.forEach { page -> pages.add(mutableStateListOf(*page.strokes.toTypedArray())) }
        pageStyle = runCatching { PageStyle.valueOf(content.pageStyle) }.getOrDefault(PageStyle.BLANK)
        currentPageIndex = 0
    }

    fun commitStroke(pageIndex: Int, points: List<Offset>, tool: Tool) {
        if (points.isEmpty()) return
        while (pageIndex >= pages.size) pages.add(mutableStateListOf())
        val stroke = StrokeData(
            points = points,
            colorArgb = pencilColorArgb,
            widthPx = if (tool == Tool.ERASER) eraserWidthPx else pencilWidthPx,
            isEraser = tool == Tool.ERASER
        )
        pages[pageIndex].add(stroke)
        scheduleContentSave()
    }

    fun goToNextPage() {
        if (currentPageIndex == pages.size - 1) pages.add(mutableStateListOf())
        currentPageIndex++
        scheduleContentSave()
    }

    fun goToPreviousPage() {
        if (currentPageIndex > 0) currentPageIndex--
    }

    fun toggleToolbar() {
        toolbarVisible = !toolbarVisible
    }

    fun openLibrary() {
        libraryVisible = true
    }

    fun closeLibrary() {
        libraryVisible = false
    }

    fun selectTool(tool: Tool) {
        currentTool = tool
    }

    fun changeInputMode(mode: InputMode) {
        inputMode = mode
    }

    fun setPencilColor(argb: Long) {
        pencilColorArgb = argb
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

    fun changePageStyle(style: PageStyle) {
        pageStyle = style
        scheduleContentSave()
    }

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

    fun createNotebook() {
        saveContentNow()
        val id = UUID.randomUUID().toString()
        val name = "Cuaderno ${notebooks.size + 1}"
        repository.saveNotebookContent(id, NotebookContentDto())
        notebooks.add(NotebookMeta(id, name, System.currentTimeMillis()))
        currentNotebookId = id
        loadNotebookInto(id)
        saveLibraryIndexNow()
        libraryVisible = false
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

    private var contentSaveJob: Job? = null
    private var librarySaveJob: Job? = null

    private fun currentContent() = NotebookContentDto(
        pages = pages.map { Page(it.toList()).toDto() },
        pageStyle = pageStyle.name
    )

    private fun currentLibraryDto() = LibraryDto(
        notebooks = notebooks.map { NotebookMetaDto(it.id, it.name, it.createdAt) },
        lastOpenId = currentNotebookId,
        pencilColorArgb = pencilColorArgb,
        pencilWidthPx = pencilWidthPx,
        eraserWidthPx = eraserWidthPx
    )

    private fun scheduleContentSave() {
        contentSaveJob?.cancel()
        val id = currentNotebookId
        contentSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            repository.saveNotebookContent(id, currentContent())
        }
    }

    private fun scheduleLibrarySave() {
        librarySaveJob?.cancel()
        librarySaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400)
            repository.saveLibrary(currentLibraryDto())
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
}
