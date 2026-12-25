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
import org.json.JSONObject
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.URI
import java.util.Locale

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

    private fun search(query: String): List<WebHit> {
        try {
            val address = Uri.parse("https://html.duckduckgo.com/html/").buildUpon().appendQueryParameter("q", query).build()
            val hits = duckDuckGoHits(fetcher.get(address.toString()).html())
            if (hits.isNotEmpty()) return hits
        } catch (e: WebBusyException) {
            Log.w(TAG, "The search engine is busy, using Wikipedia: ${e.message}")
        }
        return wikipedia(query)
    }

    private fun wikipedia(query: String): List<WebHit> {
        val language = Locale.getDefault().language
        val address = Uri.parse("https://$language.wikipedia.org/w/api.php").buildUpon()
            .appendQueryParameter("action", "query").appendQueryParameter("format", "json")
            .appendQueryParameter("list", "search").appendQueryParameter("srlimit", "5").appendQueryParameter("srprop", "")
            .appendQueryParameter("srsearch", query).build()
        val found = JSONObject(String(fetcher.get(address.toString()).body)).optJSONObject("query")?.optJSONArray("search")
            ?: return emptyList()
        return (0 until found.length()).map { found.getJSONObject(it).getString("title") }
            .map { WebHit(it, "https://$language.wikipedia.org/wiki/${Uri.encode(it.replace(' ', '_'))}") }
    }

    companion object {
        private const val TAG = "WebResearch"
        private const val MIN_TEXT = 120

        /** Results without advertisements, one per website, PDFs left out. */
        fun duckDuckGoHits(page: Document): List<WebHit> =
            page.select(".result:not(.result--ad) a.result__a").mapNotNull { link ->
                val target = Regex("[?&]uddg=([^&]+)").find(link.attr("href"))?.groupValues?.get(1)
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: link.attr("href")
                if (!target.startsWith("http") || target.endsWith(".pdf", ignoreCase = true)) null
                else WebHit(link.text(), target)
            }.distinctBy { runCatching { URI(it.url).host }.getOrNull() ?: it.url }
    }
}
