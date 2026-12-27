package com.carangels.app.data

import android.content.Context
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File

/**
 * Reads every document once, in the background and on the phone, so its pages can be searched.
 * Text comes from the PDF itself when it has any, and from text recognition for scanned pages, photos, the labels in
 * drawings and the pictures of a video. [DocumentStudy] later adds what the model sees and hears.
 */
class DocumentReader(
    private val context: Context,
    private val dao: GarageDao,
    private val files: GarageFiles,
    private val pictures: PagePictures,
) {
    private val ocr = PageOcr()

    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            PDFBoxResourceLoader.init(context)
            // Documents that an older version of the app read less well. Their pages stay usable until they are replaced.
            dao.readAgain(VERSION)
            dao.observeNextToRead().filterNotNull().collect { read(it.id) }
        }
    }

    private suspend fun read(documentId: String) {
        // The notification may be older than the last document we finished.
        val document = dao.document(documentId)?.takeIf { it.readState == ReadState.WAITING } ?: return
        val state = try {
            when (document.kind) {
                DocumentKind.PDF -> readPdf(document)
                DocumentKind.IMAGE -> {
                    val text = pictures.load(document, page = 1, width = OCR_WIDTH)?.let(ocr::text).orEmpty()
                    dao.addPage(document.page(1, "${document.title}\n$text", hasPicture = true))
                }
                DocumentKind.VIDEO -> readVideo(document)
            }
            ReadState.READY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read a ${document.kind}", e)
            ReadState.FAILED
        }
        dao.finishReading(documentId, state, VERSION)
    }

    private suspend fun readPdf(document: CarDocument) {
        val count = pictures.pageCount(document)
        openText(files.document(document)).use { pdf ->
            val text = pdf?.let(::PdfText)
            for (number in document.pagesRead + 1..count) {
                if (dao.document(document.id) == null) return // Deleted meanwhile.
                // Noted before reading: if a damaged page crashes the app, the next launch continues after it.
                dao.setProgress(document.id, count, number)
                dao.addPage(pdfPage(document, text, number))
            }
        }
    }

    private fun pdfPage(document: CarDocument, pdf: PdfText?, number: Int): DocumentPage {
        val printed = pdf?.page(number).orEmpty()
        val scanned = printed.trim().length < MIN_PRINTED_TEXT
        val hasImage = !scanned && pdf?.hasImage(number) == true
        val text = when {
            scanned -> pictures.load(document, number, OCR_WIDTH)?.let(ocr::text).orEmpty()
            // Manuals often print the labels of a drawing, or a whole table, as part of a picture.
            hasImage -> listOf(printed, pictures.load(document, number, OCR_WIDTH)?.let { inPictures(it, printed) }.orEmpty())
                .filter { it.isNotBlank() }.joinToString("\n")
            else -> printed
        }
        val hasPicture = hasImage || text.length < SPARSE_TEXT || CAPTION.containsMatchIn(text)
        return document.page(number, listOfNotNull(pdf?.section(number), text).joinToString("\n"), hasPicture)
    }

    /** The text that is on the page but not in the PDF's own text. */
    private fun inPictures(page: android.graphics.Bitmap, printed: String): String {
        val known = words(printed).toSet()
        return PageOcr.order(ocr.lines(page).filter { line -> words(line.text).let { words -> words.isNotEmpty() && words.count { it !in known } * 2 > words.size } })
    }

    private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    private suspend fun readVideo(document: CarDocument) {
        val video = VideoReader(files.document(document))
        val seconds = video.seconds
        val kept = mutableListOf<Int>()
        video.moments(OCR_WIDTH / 2) { second, picture ->
            if (dao.document(document.id) == null) return@moments false
            dao.setProgress(document.id, VideoReader.page(seconds), VideoReader.page(second))
            val number = VideoReader.page(second)
            // The title on every moment, because it often is the only word about the job.
            dao.addPage(document.page(number, "${document.title}\n${ocr.text(picture)}".trim(), hasPicture = true))
            kept += number
            true
        }
        if (kept.isEmpty()) dao.addPage(document.page(1, document.title, hasPicture = true)).also { kept += 1 }
        dao.keepPages(document.id, kept)
    }

    /** Null when the PDF is too damaged or large for the text extractor. Its pages then go through OCR. */
    private fun openText(file: File): PDDocument? = try {
        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir))
    } catch (e: Exception) {
        Log.w(TAG, "No text layer, using OCR", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Too large for text extraction, using OCR", e)
        null
    }

    private fun CarDocument.page(number: Int, text: String, hasPicture: Boolean) =
        DocumentPage(documentId = id, carId = carId, number = number, text = text, hasPicture = hasPicture)

    companion object {
        /** Goes up when reading gets better, so documents already in the garage are read again. */
        const val VERSION = 2
        private const val TAG = "DocumentReader"
        private const val OCR_WIDTH = 1600
        private const val MIN_PRINTED_TEXT = 30
        private const val SPARSE_TEXT = 500
        private val CAPTION = Regex(
            """\b(fig(ure|\.)?\s*\d|diagram|schematic|exploded|wiring|illustration|sch[ée]ma|vue [ée]clat[ée]e|planche)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
