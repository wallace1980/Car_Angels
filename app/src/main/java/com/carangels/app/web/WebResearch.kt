package com.carangels.app.web

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.carangels.app.data.PageSearch
import com.carangels.app.data.WebPage
import com.carangels.app.data.WebPicture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jsoup.nodes.Document
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer

data class WebHit(val title: String, val url: String)

/** What web research found: pages to read, and drawings or photos from them. */
class WebFindings(val pages: List<WebPage>, val pictures: List<WebPicture>)

/** Searches the web and reads the best pages. Used only when the owner turns web research on. */
class WebResearch(private val fetcher: WebFetcher) {
    private class Read(val page: WebPage, val images: List<ImageHit>)

    /**
     * @param query what the search engine receives
     * @param topic the words that choose the useful part of each page
     * @throws IOException when the phone is offline or no search engine answers
     */
    suspend fun read(query: String, topic: String, pages: Int = 3, excerpt: Int = 700): List<WebPage> = withContext(Dispatchers.IO) {
        readAll(search(query), topic, pages, excerpt).map { it.page }
    }

    /** Like [read], and also fetches up to [pictures] drawings and photos that belong to the topic. */
    suspend fun readWithPictures(query: String, topic: String, pages: Int, excerpt: Int, pictures: Int = 3): WebFindings = withContext(Dispatchers.IO) {
        val read = readAll(search(query), topic, pages, excerpt)
        val found = read.flatMapIndexed { index, it -> it.images.map { image -> Triple(index, it.page, image) } }.toMutableList()
        if (found.size < pictures) {
            // Pages that explain in words often have no drawing. A second search asks for one, and may fail.
            val known = read.map { it.page.url }.toSet()
            try {
                readAll(search("$query diagram").filter { it.url !in known }, topic, pages = 3, excerpt = excerpt).forEach { page ->
                    found += page.images.map { Triple(NOT_CITED, page.page, it) }
                }
            } catch (e: IOException) {
                Log.i(TAG, "No second search: ${e.message}")
            }
        }
        val best = found.sortedByDescending { it.third.score }.distinctBy { it.third.url }.take(pictures * 2)
        val loaded = coroutineScope {
            best.map { (index, page, image) -> async { picture(image)?.let { WebPicture(image.caption, page.url, it, source = index + 1) } } }.awaitAll()
        }
        WebFindings(read.map { it.page }, loaded.filterNotNull().take(pictures))
    }

    private suspend fun readAll(hits: List<WebHit>, topic: String, pages: Int, excerpt: Int): List<Read> {
        val search = PageSearch.forQuestion(topic)
        return coroutineScope {
            // A few extra, because some pages refuse to be read.
            hits.take(pages + 3).map { hit ->
                async {
                    try {
                        val page = fetcher.get(hit.url)
                        if (!page.isHtml) return@async null
                        val html = page.html()
                        val text = search.excerpt(PageText.of(html), excerpt)
                        if (text.length < MIN_TEXT) null else Read(WebPage(hit.title, hit.url, text), PageImages.of(html, search))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) { // Any website can fail in any way. The others still count.
                        Log.i(TAG, "Skipped a page: ${e.message}")
                        null
                    }
                }
            }.awaitAll().filterNotNull().take(pages)
        }
    }

    /** The picture as a JPEG of a reasonable size, or null when it is too small to help. */
    private fun picture(image: ImageHit): ByteArray? = try {
        val fetched = fetcher.get(image.url, MAX_PICTURE)
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(fetched.body))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val widest = maxOf(info.size.width, info.size.height)
            if (widest > MAX_SIDE) decoder.setTargetSize((info.size.width.toLong() * MAX_SIDE / widest).toInt().coerceAtLeast(1), (info.size.height.toLong() * MAX_SIDE / widest).toInt().coerceAtLeast(1))
        }
        if (bitmap.width < MIN_WIDTH || bitmap.height < MIN_HEIGHT || bitmap.width > bitmap.height * 5) null
        else ByteArrayOutputStream().also { onWhite(bitmap).compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    } catch (e: Exception) {
        Log.i(TAG, "Skipped a picture: ${e.message}")
        null
    }

    /** A JPEG has no transparency, and black lines on a transparent ground would disappear. */
    private fun onWhite(bitmap: Bitmap): Bitmap = if (!bitmap.hasAlpha()) bitmap else
        Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) } }

    /** The first engine that answers with results. */
    private fun search(query: String): List<WebHit> {
        var busy: WebBusyException? = null
        for (engine in SearchEngine.entries) {
            try {
                val hits = engine.hits(fetcher.get(engine.address + Uri.encode(query)).html())
                if (hits.isNotEmpty()) return hits
            } catch (e: WebBusyException) {
                Log.w(TAG, "$engine is busy: ${e.message}")
                busy = e
            }
        }
        busy?.let { throw it }
        return emptyList()
    }

    companion object {
        private const val TAG = "WebResearch"
        private const val MIN_TEXT = 120
        private const val MAX_PICTURE = 4_000_000
        private const val MAX_SIDE = 1400
        private const val MIN_WIDTH = 280
        private const val MIN_HEIGHT = 180

        /** One less than 0, because positions become numbers from 1. A picture of a page the answer does not read. */
        private const val NOT_CITED = -1
    }
}

/**
 * Free search engines that only open in the owner's browser. Both forbid programs on their result pages: see
 * google.com/robots.txt and qwant.com/robots.txt. Qwant's own interface also refuses other apps with code 403, and
 * Google's search service for programs takes no new customers.
 */
enum class BrowserSearch(val label: String, private val start: String) {
    QWANT("Qwant", "https://www.qwant.com/?t=web&q="),
    GOOGLE("Google", "https://www.google.com/search?q="),
    ;

    fun address(query: String): String = start + URLEncoder.encode(query, "UTF-8")
}

/**
 * Free search engines that need no account and whose robots.txt allows programs, checked in December 2026. Tried from
 * the top. The two DuckDuckGo pages run separately, so one often answers while the other is busy.
 *
 * @param links the result links on the page, without advertisements
 */
enum class SearchEngine(val address: String, private val links: String) {
    DUCKDUCKGO("https://html.duckduckgo.com/html/?q=", ".result:not(.result--ad) a.result__a"),
    DUCKDUCKGO_LITE("https://lite.duckduckgo.com/lite/?q=", "tr:not(.result-sponsored) a.result-link"),
    ;

    /** Results in order, one per website. PDFs are left out because they take too long to read for one answer. */
    fun hits(page: Document): List<WebHit> =
        page.select(links).mapNotNull { link ->
            // Results go through a DuckDuckGo address that contains the real one.
            val target = Regex("[?&]uddg=([^&]+)").find(link.attr("href"))?.groupValues?.get(1)
                ?.let { URLDecoder.decode(it, "UTF-8") } ?: link.attr("href")
            val host = runCatching { URI(target).host }.getOrNull()?.removePrefix("www.") ?: return@mapNotNull null
            val leftOut = host.endsWith("wikipedia.org") || host.endsWith("duckduckgo.com") || target.endsWith(".pdf", ignoreCase = true)
            if (leftOut) null else host to WebHit(link.text(), target)
        }.distinctBy { it.first }.map { it.second }
}
