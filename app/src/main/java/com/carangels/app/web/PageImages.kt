package com.carangels.app.web

import com.carangels.app.data.PageSearch
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** A picture on a web page that may help with the job. */
data class ImageHit(val url: String, val caption: String, val score: Int)

/** Chooses the drawings and photos of a web page that belong to a question, by the words around them. */
object PageImages {
    private val DRAWING = Regex(
        """diagram|schematic|exploded|torque|sequence|wiring|cross.?section|cutaway|assembly|parts.?list|figure|\bfig\b|sch[ée]ma|[ée]clat[ée]|croquis|esquema|despiece|esploso|schaltplan|explosion|zeichnung""",
        RegexOption.IGNORE_CASE,
    )
    private val USELESS = Regex(
        """logo|icon|avatar|banner|sprite|button|badge|emoji|smil|gravatar|profile|author|advert|\bads?\b|pixel|spacer|share|social|facebook|twitter|instagram|pinterest|payment|cart|flag|rating|star|thumb.?up|cookie|video|vidéo|vídeo|youtube|tutorial|\btips\b|playlist""",
        RegexOption.IGNORE_CASE,
    )
    private val PHOTO = Regex("""\.(?:jpe?g|png|webp)(?:$|[?#])""", RegexOption.IGNORE_CASE)

    fun of(page: Document, topic: PageSearch, most: Int = 3): List<ImageHit> =
        page.select("img").mapNotNull { hit(it, topic) }.distinctBy { it.url }.sortedByDescending { it.score }.take(most)

    private fun hit(image: Element, topic: PageSearch): ImageHit? {
        val address = address(image) ?: return null
        val width = image.attr("width").filter(Char::isDigit).toIntOrNull()
        val height = image.attr("height").filter(Char::isDigit).toIntOrNull()
        if ((width != null && width < MIN_SIDE) || (height != null && height < MIN_SIDE)) return null
        val file = address.substringBefore('?').substringAfterLast('/').replace(Regex("%[0-9A-Fa-f]{2}"), " ").replace(Regex("[-_%+.]+|(?<=\\p{Ll})(?=\\p{Lu})"), " ")
        val label = listOf(image.attr("alt"), image.attr("title")).firstOrNull { it.isNotBlank() }.orEmpty()
        if (USELESS.containsMatchIn("${image.className()} ${image.id()} $file $label")) return null
        if (image.parents().any { it.normalName() in PAGE_PARTS }) return null
        val caption = image.closest("figure")?.selectFirst("figcaption")?.text().orEmpty()
        val near = image.closest("p, figure, div, td, li")?.previousElementSibling()?.text().orEmpty().takeLast(NEAR)
        // What is written on the picture itself says more than the text above it.
        val own = topic.matches("$label $caption $file")
        val drawing = DRAWING.containsMatchIn("$label $caption $file")
        val score = own * 3 + topic.matches(near) + if (drawing) 4 else 0
        if (own == 0 && !(drawing && topic.matches(near) > 0)) return null
        return ImageHit(address, listOf(caption, label, file.substringBeforeLast(' ')).first { it.isNotBlank() }.trim().take(MAX_CAPTION), score)
    }

    /** The large version when the page links to it, else the picture itself. Many pages load it later, from another attribute. */
    private fun address(image: Element): String? {
        val link = image.closest("a")?.absUrl("href").orEmpty()
        val candidates = listOf(link.takeIf { PHOTO.containsMatchIn(it) }.orEmpty(), largest(image)) +
            listOf("data-src", "data-lazy-src", "data-original", "src").map(image::absUrl)
        return candidates.firstOrNull { it.startsWith("http") && !it.substringBefore('?').endsWith(".svg", ignoreCase = true) && !it.substringBefore('?').endsWith(".gif", ignoreCase = true) }
    }

    private fun largest(image: Element): String =
        listOf(image.attr("srcset"), image.attr("data-srcset")).firstOrNull { it.isNotBlank() }?.split(Regex(",\\s+"))
            ?.map { it.trim().split(Regex("\\s+")) }
            ?.filter { it.size == 2 && it[1].endsWith("w") }
            ?.filter { (it[1].dropLast(1).toIntOrNull() ?: 0) <= MAX_WIDTH }
            ?.maxByOrNull { it[1].dropLast(1).toIntOrNull() ?: 0 }
            ?.let { image.absUrl("src").let { base -> runCatching { java.net.URL(java.net.URL(base.ifEmpty { image.baseUri() }), it[0]).toString() }.getOrNull() } }.orEmpty()

    private val PAGE_PARTS = setOf("header", "footer", "nav", "aside")
    private const val MIN_SIDE = 180
    private const val MAX_WIDTH = 2000
    private const val NEAR = 300
    private const val MAX_CAPTION = 120
}
