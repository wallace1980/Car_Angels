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

    fun of(page: Bitmap): List<Bitmap> {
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
        return FigureFinder.find(pixels, page.width, page.height, prose, words).map { Bitmap.createBitmap(page, it.left, it.top, it.width, it.height) }
    }

    private fun Rect.area(margin: Int) = Area(left - margin, top - margin, right + margin, bottom + margin)

    private companion object {
        const val PROSE = 5
    }
}
