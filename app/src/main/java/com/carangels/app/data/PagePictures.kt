package com.carangels.app.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.IOException

/** Turns any document page into a picture. Call from a background thread. */
class PagePictures(private val files: GarageFiles) {
    fun load(document: CarDocument, page: Int, width: Int): Bitmap? = load(files.document(document), document.kind, page, width)

    /** The page at the given width, or null when the file cannot be shown. */
    fun load(file: File, kind: DocumentKind, page: Int, width: Int): Bitmap? = try {
        when (kind) {
            DocumentKind.PDF -> pdfPage(file, page, width)
            DocumentKind.IMAGE -> photo(file, width)
            DocumentKind.VIDEO -> videoFrame(file, page, width)
        }
    } catch (e: Exception) { // Damaged files make these Android classes fail in many different ways.
        Log.w("PagePictures", "Could not show page $page of a $kind", e)
        null
    }

    fun pageCount(document: CarDocument): Int = pageCount(files.document(document))

    fun pageCount(pdf: File): Int = try {
        openPdf(pdf) { it.pageCount }
    } catch (e: SecurityException) {
        throw IOException("The PDF is protected by a password", e)
    }

    private fun pdfPage(file: File, page: Int, width: Int): Bitmap = openPdf(file) { pdf ->
        pdf.openPage(page - 1).use {
            // Wide fold-out diagrams get more pixels, within a limit that is safe for memory.
            val height = (width.toLong() * it.height / it.width).toInt().coerceIn(1, width * 3)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.WHITE)
                it.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    private fun photo(file: File, width: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            if (info.size.width > width) {
                decoder.setTargetSize(width, (width.toLong() * info.size.height / info.size.width).toInt().coerceAtLeast(1))
            }
        }

    private fun videoFrame(file: File, page: Int, width: Int): Bitmap? = MediaMetadataRetriever().use {
        it.setDataSource(file.path)
        // Many videos start with a black picture.
        it.getScaledFrameAtTime(maxOf(500_000L, VideoReader.second(page) * 1_000_000L), MediaMetadataRetriever.OPTION_CLOSEST, width, width)
    }

    private fun <T> openPdf(file: File, block: (PdfRenderer) -> T): T =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use(block)
        }
}
