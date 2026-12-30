package com.carangels.app.notes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.PagePictures
import com.carangels.app.data.ShownPage
import com.carangels.app.ui.theme.Accent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Puts the drawings of the manual beside the steps that cite their page. When a step names a letter of the drawing, such
 * as "the lock nut (B)", that letter gets a ring.
 */
class StepFigures(private val pictures: PagePictures, private val figures: PageFigures) {
    /** @param marked the letters with a ring */
    class Figure(val page: ShownPage, val bitmap: Bitmap, val marked: List<String>)

    /** The figures of the last pages, because finding them takes a second for each page. */
    private val known = object : LinkedHashMap<Pair<String, Int>, List<PageFigures.Figure>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<String, Int>, List<PageFigures.Figure>>) = size > MAX_KNOWN
    }
    private val lock = Mutex()

    /** @return by the number of the step, from 0. Every drawing is shown once, at the step that fits best. */
    suspend fun of(steps: List<String>, pages: List<ShownPage>): Map<Int, List<Figure>> = withContext(Dispatchers.IO) {
        val found = sortedMapOf<Int, MutableList<Figure>>()
        for (page in pages.distinctBy { it.document.id to it.page }) {
            ensureActive()
            val citing = steps.indices.filter { page.position in cited(steps[it]) }
            if (citing.isEmpty()) continue
            for (figure in on(page).take(MAX_ON_PAGE)) {
                // The step that names the most letters of this drawing, or else the first one of the page.
                val step = citing.maxBy { index -> letters(steps[index], page.position).count { it in figure.labels } }
                val marked = letters(steps[step], page.position).filter { it in figure.labels }
                found.getOrPut(step) { mutableListOf() } += Figure(page, ring(figure, marked), marked)
            }
        }
        found
    }

    private suspend fun on(page: ShownPage): List<PageFigures.Figure> = lock.withLock {
        known.getOrPut(page.document.id to page.page) {
            val picture = pictures.load(page.document, page.page, WIDTH) ?: return@getOrPut emptyList()
            if (page.document.kind == DocumentKind.PDF) figures.labelled(picture) else listOf(PageFigures.Figure(picture, emptyMap()))
        }
    }

    private fun ring(figure: PageFigures.Figure, marked: List<String>): Bitmap {
        if (marked.isEmpty()) return figure.bitmap
        val copy = figure.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(copy)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Accent.ROSE.print.strong.toArgb()
            strokeWidth = WIDTH / 220f
        }
        for (letter in marked) for (at in figure.labels.getValue(letter)) canvas.drawCircle(at.exactCenterX(), at.exactCenterY(), maxOf(at.width(), at.height()) * 0.95f, paint)
        return copy
    }

    companion object {
        private const val WIDTH = 1300
        private const val MAX_KNOWN = 8
        private const val MAX_ON_PAGE = 2
        private val NUMBER = Regex("\\d+")
        private val LETTER = Regex("""\((?:fig\.?\s*)?([A-Z]|\d{1,2})\)""")

        /** The numbers of the pages a step cites. */
        fun cited(step: String): Set<Int> = NoteText.CITATION.findAll(step).flatMap { match -> NUMBER.findAll(match.value) }.map { it.value.toInt() }.toSet()

        /** The letters of parts in the sentences that cite [page]. */
        fun letters(step: String, page: Int): List<String> {
            var from = 0
            return NoteText.CITATION.findAll(step).flatMap { match ->
                val before = step.substring(from, match.range.first)
                from = match.range.last + 1
                if (NUMBER.findAll(match.value).any { it.value.toInt() == page }) LETTER.findAll(before).map { it.groupValues[1] } else emptySequence()
            }.distinct().toList()
        }
    }
}
