package com.carangels.app.web

import android.net.Uri
import android.util.Log
import com.carangels.app.data.PageSearch
import com.carangels.app.data.WebPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class WebHit(val title: String, val url: String)

/** Searches the web and reads the best pages. Used only when the owner turns web research on. */
class WebResearch(private val fetcher: WebFetcher) {
    /**
     * @param query what the search engine receives
     * @param topic the words that choose the useful part of each page
     * @throws IOException when the phone is offline or no search engine answers
     */
    suspend fun read(query: String, topic: String, pages: Int = 3, excerpt: Int = 700): List<WebPage> =
        withContext(Dispatchers.IO) {
            val hits = search(query)
            val search = PageSearch.forQuestion(topic)
            coroutineScope {
                // A few extra, because some pages refuse to be read.
                hits.take(pages + 3).map { hit ->
                    async {
                        try {
                            val page = fetcher.get(hit.url)
                            if (!page.isHtml) return@async null
                            val text = search.excerpt(PageText.of(page.html()), excerpt)
                            if (text.length < MIN_TEXT) null else WebPage(hit.title, hit.url, text)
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
