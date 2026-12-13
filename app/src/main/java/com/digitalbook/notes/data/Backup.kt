package com.digitalbook.notes.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backups are a zip of everything the app stores: the library index, every notebook,
 * the stickers and the photos. Restoring replaces all of it.
 */
object Backup {
    const val AUTO_FILE_NAME = "DigitalBook-copia-automatica.zip"
    private val TOP_FILES = listOf("library.json", "stickers.json")
    private val TOP_DIRS = listOf("notebooks", "images")

    fun write(context: Context, out: OutputStream) {
        val root = context.filesDir
        ZipOutputStream(out.buffered()).use { zip ->
            TOP_FILES.map { File(root, it) }.filter { it.isFile }.forEach { zip.addFile(it, it.name) }
            TOP_DIRS.map { File(root, it) }.filter { it.isDirectory }.forEach { dir ->
                dir.listFiles()?.filter { it.isFile }?.forEach { zip.addFile(it, "${dir.name}/${it.name}") }
            }
        }
    }

    private fun ZipOutputStream.addFile(file: File, name: String) {
        putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(this) }
        closeEntry()
    }

    /** Replaces the app's data with the backup. Returns false (and changes nothing) if it isn't a valid backup. */
    fun restore(context: Context, input: InputStream): Boolean {
        val root = context.filesDir
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val stagingPath = staging.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = File(staging, entry.name)
                // Ignore anything that would land outside the staging folder.
                if (!target.canonicalPath.startsWith(stagingPath)) continue
                val allowed = entry.name in TOP_FILES || TOP_DIRS.any { entry.name.startsWith("$it/") }
                if (entry.isDirectory || !allowed) continue
                target.parentFile?.mkdirs()
                target.outputStream().use { zip.copyTo(it) }
            }
        }
        if (!File(staging, "library.json").isFile) {
            staging.deleteRecursively()
            return false
        }
        TOP_FILES.forEach { File(root, it).delete() }
        TOP_DIRS.forEach { File(root, it).deleteRecursively() }
        staging.listFiles()?.forEach { it.copyRecursively(File(root, it.name), overwrite = true) }
        staging.deleteRecursively()
        return true
    }

    /** Writes (or overwrites) the automatic backup file inside the chosen folder. */
    fun writeToFolder(context: Context, treeUri: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        var existing: Uri? = null
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == AUTO_FILE_NAME) {
                    existing = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
                    break
                }
            }
        }
        val target = existing ?: DocumentsContract.createDocument(
            resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId), "application/zip", AUTO_FILE_NAME
        ) ?: return false
        resolver.openOutputStream(target, "wt")?.use { write(context, it) } ?: return false
        true
    }.getOrDefault(false)
}
