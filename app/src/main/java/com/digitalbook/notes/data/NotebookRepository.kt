package com.digitalbook.notes.data

import android.content.Context
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Stores a library of notebooks in app-private storage: one small index file
 * (names + which one was open + global tool preferences) plus one JSON file
 * per notebook holding its pages.
 */
class LibraryRepository(context: Context) {

    private val notebooksDir = File(context.filesDir, "notebooks").apply { mkdirs() }
    private val libraryFile = File(context.filesDir, "library.json")
    private val legacyFile = File(context.filesDir, "notebook.json")
    private val stickersFile = File(context.filesDir, "stickers.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun loadLibrary(): LibraryDto {
        if (libraryFile.exists()) {
            val loaded = runCatching { json.decodeFromString<LibraryDto>(libraryFile.readText()) }.getOrNull()
            if (loaded != null && loaded.notebooks.isNotEmpty()) return loaded
        }
        val migrated = migrateLegacyIfNeeded()
        val library = migrated ?: freshLibrary()
        saveLibrary(library)
        return library
    }

    fun saveLibrary(library: LibraryDto) {
        libraryFile.writeText(json.encodeToString(library))
    }

    fun loadNotebookContent(id: String): NotebookContentDto {
        val file = File(notebooksDir, "$id.json")
        if (!file.exists()) return NotebookContentDto()
        return runCatching { json.decodeFromString<NotebookContentDto>(file.readText()) }.getOrDefault(NotebookContentDto())
    }

    fun saveNotebookContent(id: String, content: NotebookContentDto) {
        File(notebooksDir, "$id.json").writeText(json.encodeToString(content))
    }

    fun loadStickers(): StickerLibraryDto {
        if (!stickersFile.exists()) return StickerLibraryDto()
        return runCatching { json.decodeFromString<StickerLibraryDto>(stickersFile.readText()) }.getOrDefault(StickerLibraryDto())
    }

    fun saveStickers(library: StickerLibraryDto) {
        stickersFile.writeText(json.encodeToString(library))
    }

    fun deleteNotebookContent(id: String) {
        File(notebooksDir, "$id.json").delete()
    }

    private fun freshLibrary(): LibraryDto {
        val id = UUID.randomUUID().toString()
        saveNotebookContent(id, NotebookContentDto())
        return LibraryDto(
            notebooks = listOf(NotebookMetaDto(id, "Cuaderno 1", System.currentTimeMillis())),
            lastOpenId = id
        )
    }

    private fun migrateLegacyIfNeeded(): LibraryDto? {
        if (!legacyFile.exists()) return null
        val legacy = runCatching { json.decodeFromString<LegacyNotebookDto>(legacyFile.readText()) }.getOrNull()
            ?: return null
        val id = UUID.randomUUID().toString()
        saveNotebookContent(id, NotebookContentDto(pages = legacy.pages, pageStyle = legacy.pageStyle))
        legacyFile.renameTo(File(legacyFile.parentFile, "notebook.json.bak"))
        return LibraryDto(
            notebooks = listOf(NotebookMetaDto(id, "Cuaderno 1", System.currentTimeMillis())),
            lastOpenId = id,
            pencilColorArgb = legacy.pencilColorArgb,
            pencilWidthPx = legacy.pencilWidthPx,
            eraserWidthPx = legacy.eraserWidthPx
        )
    }
}
