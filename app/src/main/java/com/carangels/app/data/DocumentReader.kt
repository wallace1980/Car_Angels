package com.carangels.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File

/**
 * Reads every document once, in the background and on the phone, so its pages can be searched.
 * Text comes from the PDF itself when it has any, and from OCR for scanned pages and photos.
 */
class DocumentReader(
    private val context: Context,
    private val dao: GarageDao,
    private val files: GarageFiles,
    private val pictures: PagePictures,
) {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            PDFBoxResourceLoader.init(context)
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
                    val text = pictures.load(document, page = 1, width = OCR_WIDTH)?.let(::recognize).orEmpty()
                    dao.addPage(document.page(1, "${document.title}\n$text", hasPicture = true))
                }
                DocumentKind.VIDEO -> dao.addPage(document.page(1, document.title, hasPicture = true))
            }
            ReadState.READY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read a ${document.kind}", e)
            ReadState.FAILED
        }
        dao.setReadState(documentId, state)
    }

    private suspend fun readPdf(document: CarDocument) {
        val count = pictures.pageCount(document)
        openText(files.document(document)).use { pdf ->
            for (number in document.pagesRead + 1..count) {
                if (dao.document(document.id) == null) return // Deleted meanwhile.
                // Noted before reading: if a damaged page crashes the app, the next launch continues after it.
                dao.setProgress(document.id, count, number)
                val printed = pdf?.let { textOf(it, number) }.orEmpty()
                val scanned = printed.trim().length < MIN_PRINTED_TEXT
                val text = if (scanned) {
                    pictures.load(document, number, OCR_WIDTH)?.let(::recognize).orEmpty()
                } else {
                    printed
                }
                val hasPicture = text.length < SPARSE_TEXT || CAPTION.containsMatchIn(text) ||
                    (!scanned && pdf != null && hasImage(pdf, number))
                dao.addPage(document.page(number, text, hasPicture))
            }
        }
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

    private fun textOf(pdf: PDDocument, number: Int): String = try {
        PDFTextStripper().apply {
            startPage = number
            endPage = number
            sortByPosition = true
        }.getText(pdf)
    } catch (e: Exception) {
        Log.w(TAG, "Page $number has no usable text", e)
        ""
    }

    private fun hasImage(pdf: PDDocument, number: Int): Boolean = runCatching {
        val resources = pdf.getPage(number - 1).resources ?: return false
        resources.xObjectNames.any(resources::isImageXObject)
    }.getOrDefault(false)

    private fun recognize(bitmap: Bitmap): String {
        val found = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        return PageRows.text(found.textBlocks.flatMap { it.lines }.map { line ->
            val box = line.boundingBox ?: Rect()
            TextLine(line.text, box.left, box.top, box.right, box.bottom)
        })
    }

    private fun CarDocument.page(number: Int, text: String, hasPicture: Boolean) =
        DocumentPage(documentId = id, carId = carId, number = number, text = text, hasPicture = hasPicture)

    private companion object {
        const val TAG = "DocumentReader"
        const val OCR_WIDTH = 1600
        const val MIN_PRINTED_TEXT = 30
        const val SPARSE_TEXT = 500
        val CAPTION = Regex(
            """\b(fig(ure|\.)?\s*\d|diagram|schematic|exploded|wiring|illustration|sch[ée]ma|vue [ée]clat[ée]e|planche)""",
            RegexOption.IGNORE_CASE,
        )
    }
}
