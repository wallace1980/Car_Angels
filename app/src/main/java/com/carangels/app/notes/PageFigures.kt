package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ExecutionException

/** Cuts the drawings and photos out of a page. Call from a background thread. */
class PageFigures {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** @param labels where the letters and numbers of the parts are in the drawing */
    class Figure(val bitmap: Bitmap, val labels: Map<String, List<Rect>>)

    fun of(page: Bitmap): List<Bitmap> = labelled(page).map { it.bitmap }

    fun labelled(page: Bitmap): List<Figure> {
        val text = try {
            Tasks.await(recognizer.process(InputImage.fromBitmap(page, 0)))
        } catch (e: ExecutionException) {
            Log.w("PageFigures", "No text recognition", e)
            return emptyList()
        } catch (e: MlKitException) {
            Log.w("PageFigures", "No text recognition", e)
            return emptyList()
        }
        val lines = text.textBlocks.flatMap { it.lines }
        // Labels in a drawing are short. Lines with several words are running text.
        val prose = lines.filter { it.elements.size >= PROSE }.mapNotNull { it.boundingBox?.area(margin = 4) }
        val words = lines.mapNotNull { it.boundingBox?.area(margin = 6) }
        val pixels = IntArray(page.width * page.height)
        page.getPixels(pixels, 0, page.width, 0, 0, page.width, page.height)
        return FigureFinder.find(pixels, page.width, page.height, prose, words).map { area ->
            val labels = lines.flatMap { it.elements }.mapNotNull { word -> LABEL.matchEntire(word.text.trim())?.let { match -> word.boundingBox?.let { match.groupValues[1] to it } } }
                .filter { (_, at) -> at.centerX() in area.left..area.left + area.width && at.centerY() in area.top..area.top + area.height }
                .groupBy({ it.first }, { (_, at) -> Rect(at).apply { offset(-area.left, -area.top) } })
            Figure(Bitmap.createBitmap(page, area.left, area.top, area.width, area.height), labels)
        }
    }

    private fun Rect.area(margin: Int) = Area(left - margin, top - margin, right + margin, bottom + margin)

    private companion object {
        const val PROSE = 5

        /** "A", "(3)", "12." */
        val LABEL = Regex("""\(?([A-Z]|\d{1,2})[).]?""")
    }
}
