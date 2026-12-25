package com.carangels.app.web

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The readable text of a web page, one block per line, without menus and scripts. */
object PageText {
    private val BLOCKS = listOf("h1", "h2", "h3", "h4", "p", "li", "tr", "dt", "dd", "pre", "blockquote")

    fun of(page: Document): String {
        val body = page.clone().body()
        body.select("script, style, noscript, nav, header, footer, aside, form, iframe, svg").remove()
        val names = BLOCKS.toSet()
        val blocks = body.select(BLOCKS.joinToString(", "))
            .filter { block -> block.parents().none { it.normalName() in names } }
            .joinToString("\n") { if (it.normalName() == "tr") cells(it) else it.text() }
        val everything = body.text()
        // Forums and old sites often put their text straight into divs.
        return if (blocks.length * 2 > everything.length) blocks else everything
    }

    private fun cells(row: Element) = row.children().joinToString(" | ") { it.text() }
}
