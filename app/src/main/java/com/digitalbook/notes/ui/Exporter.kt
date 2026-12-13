package com.digitalbook.notes.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.Density
import androidx.core.content.FileProvider
import com.digitalbook.notes.data.Page
import com.digitalbook.notes.data.PageStyle
import java.io.File

/** Turns pages into a PDF or a PNG and hands them to Android's share sheet. */
internal object Exporter {

    private fun exportDir(context: Context) = File(context.cacheDir, "exports").apply {
        deleteRecursively()
        mkdirs()
    }

    private fun safeName(name: String) = name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "Cuaderno" }

    /** One PDF page per notebook page, A4 wide. Blocking: call off the main thread. */
    fun pdf(context: Context, name: String, pages: List<Page>, style: PageStyle, widthPx: Int, heightPx: Int, density: Density): File {
        val file = File(exportDir(context), safeName(name) + ".pdf")
        val doc = PdfDocument()
        val pageW = 595
        val pageH = (pageW * heightPx.toFloat() / widthPx).toInt()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        pages.forEachIndexed { i, page ->
            val bitmap = renderPageBitmap(page, style, widthPx, heightPx, density).asAndroidBitmap()
            val pdfPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, i + 1).create())
            pdfPage.canvas.drawBitmap(bitmap, null, RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()), paint)
            doc.finishPage(pdfPage)
            bitmap.recycle()
        }
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /** The page as a PNG picture. Blocking: call off the main thread. */
    fun png(context: Context, name: String, pageNumber: Int, page: Page, style: PageStyle, widthPx: Int, heightPx: Int, density: Density): File {
        val file = File(exportDir(context), "${safeName(name)} - página $pageNumber.png")
        val bitmap = renderPageBitmap(page, style, widthPx, heightPx, density).asAndroidBitmap()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    fun share(context: Context, file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
