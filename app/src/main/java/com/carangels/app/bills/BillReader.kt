package com.carangels.app.bills

import android.content.Context
import android.net.Uri
import android.util.Log
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.BillFile
import com.carangels.app.data.Car
import com.carangels.app.data.CarSpec
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.GarageFiles
import com.carangels.app.data.PageOcr
import com.carangels.app.data.PagePictures
import com.carangels.app.data.PageSearch
import com.carangels.app.data.PdfText
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the bills of garages. Everything happens on the phone. */
class BillReader(private val context: Context, private val files: GarageFiles, private val pictures: PagePictures, private val llm: LlmEngine) {
    private val ocr = PageOcr()

    /** Copies a page or file in. The number of pages comes from the file. */
    suspend fun import(carId: String, source: Uri): BillFile = withContext(Dispatchers.IO) {
        val file = files.importBill(carId, source)
        try {
            if (file.kind == DocumentKind.PDF) file.copy(pageCount = pictures.pageCount(files.bill(carId, file))) else file
        } catch (e: Exception) {
            files.bill(carId, file).delete()
            throw e
        }
    }

    /** The words on all pages of a bill. */
    suspend fun text(carId: String, bills: List<BillFile>): String = withContext(Dispatchers.IO) {
        bills.joinToString("\n") { bill ->
            val file = files.bill(carId, bill)
            val printed = if (bill.kind == DocumentKind.PDF) printed(file) else emptyList()
            (1..bill.pageCount.coerceAtMost(MAX_PAGES)).joinToString("\n") { page ->
                printed.getOrNull(page - 1)?.takeIf { it.trim().length >= MIN_PRINTED } ?: pictures.load(file, bill.kind, page, OCR_WIDTH)?.let { BillText.rows(ocr.lines(it)) }.orEmpty()
            }
        }
    }

    private fun printed(file: java.io.File): List<String> = try {
        PDFBoxResourceLoader.init(context)
        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir)).use { pdf -> PdfText(pdf).let { text -> (1..pdf.numberOfPages.coerceAtMost(MAX_PAGES)).map(text::page) } }
    } catch (e: Exception) { // Then its pages go through text recognition.
        Log.w(TAG, "No text layer", e)
        emptyList()
    }

    val hasModel get() = llm.state.value is EngineState.Ready

    /**
     * What a bill and the owner's words say. The rules read it at once. When a model is loaded, it sorts the work too.
     *
     * @param text from [text], or empty without a bill
     */
    suspend fun read(car: Car, specs: List<CarSpec>, text: String, described: String): ReadBill = withContext(Dispatchers.Default) {
        val (day, km) = BillText.told(described, car.unit, car.country)
        // What the owner wrote counts more than what a machine read.
        val bill = BillText.read(text, car.unit, car.country).let { it.copy(date = day ?: it.date, km = km ?: it.km) }
        val told = BillText.work(described, isBill = false)
        val rules = told + bill.work.filter { line -> told.none { BillText.isSame(it, line) } }
        if (!hasModel || (text.isBlank() && described.isBlank())) return@withContext bill.copy(work = rules)
        val own = specs.filter { it.field.identifies }.map { it.value } + car.chassisNumber
        val safe = BillText.withoutNumbers(text, own)
        val words = BillText.withoutNumbers(described, own)
        val sorted = try {
            BillText.readAnswer(llm.answer(BillText.instructions(), BillText.question(PageSearch.cut(safe, MAX_TEXT), words), limit = MAX_ANSWER), "$safe\n$words")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // The rules have read the bill already.
            Log.w(TAG, "The model did not sort the bill", e)
            emptyList()
        }
        bill.copy(work = BillText.merge(sorted, rules))
    }

    private companion object {
        const val TAG = "BillReader"
        const val OCR_WIDTH = 1800
        const val MIN_PRINTED = 30
        const val MAX_PAGES = 12
        const val MAX_TEXT = 3500
        const val MAX_ANSWER = 700
    }
}
