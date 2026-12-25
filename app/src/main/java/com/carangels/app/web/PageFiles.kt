package com.carangels.app.web

import com.carangels.app.data.DocumentKind
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder

/**
 * A file that a web page links to or shows.
 *
 * @param page the title of the web page
 * @param linked false for a picture that is only part of the page, which is often decoration
 */
data class FoundFile(val url: String, val title: String, val page: String, val kind: DocumentKind, val linked: Boolean = true)

/** Finds the PDFs, videos and pictures of one web page. */
object PageFiles {
    private val KINDS = mapOf(
        DocumentKind.PDF to setOf("pdf"),
        DocumentKind.VIDEO to setOf("mp4", "m4v", "webm", "mov", "mkv", "3gp"),
        DocumentKind.IMAGE to setOf("jpg", "jpeg", "png", "webp"),
    )
    private const val SMALL_PICTURE = 200

    fun kindOf(url: URI): DocumentKind? {
        val extension = url.path.orEmpty().substringAfterLast('.', "").lowercase()
        return KINDS.entries.find { extension in it.value }?.key
    }

    fun on(page: Document): List<FoundFile> {
        val title = page.title()
        fun file(address: String, words: String, linked: Boolean): FoundFile? {
            val url = address.substringBefore('#')
            val target = runCatching { URI(url) }.getOrNull() ?: return null
            if (target.scheme != "http" && target.scheme != "https") return null
            return FoundFile(url, titleOf(words, url), title, kindOf(target) ?: return null, linked)
        }
        val links = page.select("a[href]").mapNotNull { link ->
            file(link.absUrl("href"), link.text().ifBlank { link.attr("title") }.ifBlank { link.select("img").attr("alt") }, linked = true)
        }
        val videos = page.select("video[src], video source[src]").mapNotNull { video ->
            val player = video.closest("video") ?: video
            file(video.absUrl("src"), player.attr("title").ifBlank { player.attr("aria-label") }.ifBlank { caption(player) }, linked = true)
        }
        val pictures = page.select("img").mapNotNull { picture ->
            if (isSmall(picture) || showsLinkedPicture(picture)) return@mapNotNull null
            // Many pages load pictures late and keep the real address in another attribute.
            val address = picture.absUrl("data-src").ifEmpty { picture.absUrl("src") }
            file(address, picture.attr("alt").ifBlank { picture.attr("title") }.ifBlank { caption(picture) }, linked = false)
        }
        return (links + videos + pictures).distinctBy { it.url }
    }

    /** Videos played from YouTube or Vimeo. They cannot be imported, only watched there. */
    fun embeddedVideos(page: Document): List<String> =
        page.select("iframe[src]").map { it.absUrl("src").substringBefore('?') }.filter { EMBEDDED.containsMatchIn(it) }

    private val EMBEDDED = Regex("""//(www\.)?(youtube\.com|youtube-nocookie\.com|player\.vimeo\.com)/""")

    private fun caption(element: Element) = element.closest("figure")?.select("figcaption")?.text().orEmpty()

    private fun isSmall(picture: Element) =
        listOf("width", "height").any { side -> picture.attr(side).removeSuffix("px").toIntOrNull()?.let { it < SMALL_PICTURE } == true }

    /** A preview of a larger picture, which is already in the list through its link. */
    private fun showsLinkedPicture(picture: Element): Boolean =
        picture.closest("a[href]")?.let { link -> runCatching { kindOf(URI(link.absUrl("href"))) }.getOrNull() == DocumentKind.IMAGE } == true

    /** The link's own words, unless they only say "download". */
    fun titleOf(linkText: String, url: String): String {
        val text = linkText.replace(Regex("\\s+"), " ").trim()
        val says = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in EMPTY_WORDS }
        val name = runCatching { fileName(url) }.getOrDefault("")
        return (if (says.isEmpty()) name.ifEmpty { text } else text).ifEmpty { url.substringAfter("://") }.take(120)
    }

    fun fileName(url: String): String =
        URLDecoder.decode(url.substringBefore('?').substringAfterLast('/').replace("+", "%2B"), "UTF-8")
            .replace(Regex("\\.\\w{2,4}$"), "").replace(Regex("[_-]+"), " ").trim()

    private val EMPTY_WORDS = (
        "pdf jpg jpeg png mp4 video download here click view open file the télécharger ici voir herunterladen hier ansehen " +
            "descargar aquí ver scarica scaricare qui vedi"
        ).split(" ").toSet()
}
