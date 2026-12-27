package com.carangels.app.data

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Reads the letters in a picture. Call from a background thread. */
class PageOcr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun lines(bitmap: Bitmap): List<TextLine> =
        Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0))).textBlocks.flatMap { it.lines }.map { line ->
            val box = line.boundingBox ?: Rect()
            TextLine(line.text, box.left, box.top, box.right, box.bottom)
        }

    /** The text of a scanned page, with its columns and tables in order. */
    fun text(bitmap: Bitmap): String = order(lines(bitmap))

    companion object {
        fun order(lines: List<TextLine>): String =
            if (PageLayout.hasColumns(lines) || isTable(lines)) PageLayout.text(lines) else PageRows.text(lines)

        /** Several rows with three or more cells. Text recognition would give such a table column by column. */
        private fun isTable(lines: List<TextLine>): Boolean = lines.count { line ->
            lines.count { other -> minOf(line.bottom, other.bottom) - maxOf(line.top, other.top) > minOf(line.height, other.height) / 2 } >= 3
        } >= 9
    }
}
