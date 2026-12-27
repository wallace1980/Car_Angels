package com.carangels.app.data

import android.util.Log
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.StringWriter

/** The printed text of a PDF, in reading order. */
class PdfText(private val pdf: PDDocument) {
    private val sections by lazy { runCatching { readSections() }.getOrDefault(emptyMap()) }

    fun page(number: Int): String = try {
        val pieces = Pieces().apply {
            startPage = number
            endPage = number
            writeText(pdf, StringWriter())
        }.found
        PageLayout.text(pieces)
    } catch (e: Exception) { // Damaged fonts make PDFBox fail in many ways.
        Log.w("PdfText", "Page $number has no usable text", e)
        ""
    }

    /** The chapter in the PDF's own table of contents that this page belongs to, such as "Brakes > Front pads". */
    fun section(number: Int): String? = sections.filterKeys { it <= number }.maxByOrNull { it.key }?.value

    fun hasImage(number: Int): Boolean = runCatching {
        val resources = pdf.getPage(number - 1).resources ?: return false
        resources.xObjectNames.any(resources::isImageXObject)
    }.getOrDefault(false)

    private fun readSections(): Map<Int, String> {
        val outline = pdf.documentCatalog.documentOutline ?: return emptyMap()
        val pages = pdf.pages.withIndex().associate { (index, page) -> page.cosObject to index + 1 }
        val found = sortedMapOf<Int, String>()
        fun visit(node: PDOutlineNode, path: List<String>) {
            var item: PDOutlineItem? = node.firstChild
            while (item != null && found.size < MAX_SECTIONS) {
                val here = path + item.title.orEmpty().trim()
                item.findDestinationPage(pdf)?.let { pages[it.cosObject] }?.let { found[it] = here.takeLast(3).joinToString(" > ").take(MAX_SECTION) }
                if (path.size < MAX_DEPTH) visit(item, here)
                item = item.nextSibling
            }
        }
        visit(outline, emptyList())
        return found
    }

    /** Collects words that stand close together, with their place on the page in tenths of a point. */
    private class Pieces : PDFTextStripper() {
        val found = mutableListOf<TextLine>()

        init {
            sortByPosition = true
        }

        override fun writeString(text: String, positions: List<TextPosition>) {
            val first = positions.firstOrNull() ?: return
            val last = positions.last()
            val height = positions.maxOf { it.heightDir }.coerceAtLeast(first.fontSizeInPt * 0.5f)
            val word = TextLine(
                text, (first.xDirAdj * SCALE).toInt(), ((first.yDirAdj - height) * SCALE).toInt(),
                ((last.xDirAdj + last.widthDirAdj) * SCALE).toInt(), (first.yDirAdj * SCALE).toInt(),
            )
            val before = found.lastOrNull()
            val gap = before?.let { word.left - it.right }
            // A space is about a third of the letter height. Three times that much is another column or cell.
            val joined = before != null && gap != null && gap < word.height * 1.2 && gap > -word.height &&
                minOf(before.bottom, word.bottom) - maxOf(before.top, word.top) > minOf(before.height, word.height) / 2
            if (joined) {
                found[found.lastIndex] = TextLine(
                    before!!.text + (if (before.text.endsWith(' ') || word.text.startsWith(' ')) "" else " ") + word.text,
                    before.left, minOf(before.top, word.top), word.right, maxOf(before.bottom, word.bottom),
                )
            } else {
                found += word
            }
        }
    }

    private companion object {
        const val SCALE = 10
        const val MAX_SECTIONS = 2000
        const val MAX_DEPTH = 3
        const val MAX_SECTION = 120
    }
}
