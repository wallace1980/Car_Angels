package com.carangels.app.web

import android.content.Context
import android.util.Log
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.DocumentLimitException
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.Store
import com.carangels.app.data.WebSite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.URI
import java.util.PriorityQueue

sealed interface ScanState {
    data class Reading(val pages: Int, val pdfs: Int) : ScanState
    data object Choosing : ScanState
    data class Downloading(val done: Int, val total: Int) : ScanState

    /** @param leftOut PDFs that did not look like technical documents or could not be downloaded */
    data class Done(val added: Int, val leftOut: Int, val garageFull: Boolean) : ScanState
    data class Failed(val reason: String) : ScanState
    data object Refused : ScanState

    val isRunning get() = this is Reading || this is Choosing || this is Downloading
}

/**
 * Goes through a website for its technical PDFs and adds them to one car. It continues when the owner leaves the
 * screen, and stops when Android closes the app. A scan is only used up when it added at least one document.
 */
class SiteScanner(
    private val context: Context,
    private val fetcher: WebFetcher,
    private val garage: GarageRepository,
    private val llm: LlmEngine,
    private val store: Store,
    private val scope: CoroutineScope,
) {
    private val _states = MutableStateFlow(emptyMap<String, ScanState>())

    /** By website id. Websites not scanned since the app started are absent. */
    val states: StateFlow<Map<String, ScanState>> = _states.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()

    /** One scan at a time, so the last remaining scan cannot be used twice. */
    fun start(site: WebSite) {
        if (store.siteScans.value <= 0 || _states.value.values.any { it.isRunning }) return
        set(site, ScanState.Reading(0, 0))
        jobs[site.id] = scope.launch(Dispatchers.IO) {
            try {
                scan(site)
            } catch (e: CancellationException) {
                _states.update { it - site.id }
                throw e
            } catch (e: Exception) { // Websites can fail in any way.
                Log.w(TAG, "Scan failed", e)
                set(site, ScanState.Failed(e.message ?: e.toString()))
            }
        }
    }

    fun cancel(site: WebSite) {
        jobs.remove(site.id)?.cancel()
    }

    private suspend fun scan(site: WebSite) {
        val car = garage.car(site.carId) ?: return
        val found = crawl(site) ?: return set(site, ScanState.Refused)
        val fresh = found.filterNot { garage.hasDocumentFrom(site.carId, it.url) }
        set(site, ScanState.Choosing)
        val chosen = choose(fresh, car)

        var added = 0
        var full = false
        for ((index, pdf) in chosen.withIndex()) {
            set(site, ScanState.Downloading(index, chosen.size))
            if (context.filesDir.usableSpace < MIN_FREE_SPACE) throw IOException("There is too little free storage")
            try {
                garage.addPdf(site.carId, pdf.title, pdf.url) { fetcher.downloadPdf(pdf.url, it, MAX_PDF) }
                added++
                // Charged with the first document, so closing the app halfway does not make a scan free.
                if (added == 1) store.useSiteScan()
            } catch (_: DocumentLimitException) {
                full = true
                break
            } catch (e: IOException) {
                Log.i(TAG, "Skipped a PDF: ${e.message}")
            }
            currentCoroutineContext().ensureActive()
            delay(PAUSE)
        }
        garage.setScanned(site, added)
        set(site, ScanState.Done(added, fresh.size - added, full))
    }

    /** All PDF links on the website, or null when its robots.txt does not allow programs. */
    private suspend fun crawl(site: WebSite): List<PdfLink>? {
        val first = fetchFirst(site.url)
        if (first.contentType.startsWith("application/pdf")) return listOf(PdfLink(first.url, fileName(first.url), ""))
        val start = URI(first.url)
        val robots = robotsOf(start)
        if (!robots.allows(path(start))) return null

        val seen = mutableSetOf(key(first.url))
        // Pages that mention manuals or maintenance come first, then those closest to the start.
        val queue = PriorityQueue(compareBy<Link> { -it.score }.thenBy { it.depth })
        val pdfs = linkedMapOf<String, PdfLink>()
        var pages = 0
        var requests = 1
        var refusals = 0
        var page: Fetched? = first
        var depth = 0
        while (true) {
            if (page?.isHtml == true) {
                pages++
                val html = page.html()
                val title = html.title()
                for (link in html.select("a[href]")) {
                    val url = link.absUrl("href").substringBefore('#')
                    val target = runCatching { URI(url) }.getOrNull() ?: continue
                    if (target.scheme != "http" && target.scheme != "https") continue
                    if (isPdf(target)) {
                        if (pdfs.size < MAX_PDFS && allowed(robots, start, target)) {
                            pdfs.getOrPut(key(url)) { PdfLink(url, titleOf(link.text(), url), title) }
                        }
                    } else if (depth < MAX_DEPTH && sameSite(start, target) && robots.allows(path(target)) && !isFile(target) && seen.add(key(url))) {
                        queue += Link(url, depth + 1, PdfChoice.score("${link.text()} ${target.path}"))
                    }
                }
            }
            set(site, ScanState.Reading(pages, pdfs.size))
            // Broken links count too, and a server in trouble is left alone.
            if (requests >= MAX_PAGES || refusals >= MAX_REFUSALS) break
            val next = queue.poll() ?: break
            delay(PAUSE)
            depth = next.depth
            requests++
            page = try {
                fetcher.get(next.url).also { refusals = 0 }
            } catch (e: IOException) {
                if (e is WebBusyException) refusals++
                Log.i(TAG, "Skipped a page: ${e.message}")
                null
            }
        }
        return pdfs.values.toList()
    }

    /** Many sites about old cars never moved to https. */
    private fun fetchFirst(url: String): Fetched = try {
        fetcher.get(url)
    } catch (e: IOException) {
        if (!url.startsWith("https://")) throw e
        fetcher.get("http://" + url.removePrefix("https://"))
    }

    private fun robotsOf(site: URI): Robots = try {
        Robots.parse(String(fetcher.get("${site.scheme}://${site.authority}/robots.txt", 200_000).body))
    } catch (e: IOException) {
        Robots.NONE
    }

    /** Clear cases go by their words. The assistant decides about the rest when a model is loaded. */
    private suspend fun choose(found: List<PdfLink>, car: Car): List<PdfLink> {
        val about = PdfChoice(car)
        val (sure, others) = found.partition { about.isWanted(it) }
        val unsure = others.filterNot { about.isUnwanted(it) }
        val picked = if (llm.state.value is EngineState.Ready) {
            unsure.chunked(12).flatMap { batch ->
                val answer = llm.answer(PdfChoice.INSTRUCTIONS, PdfChoice.question(car, batch))
                PdfChoice.numbers(answer, batch.size).map { batch[it] }
            }
        } else {
            emptyList()
        }
        return (sure + picked).sortedByDescending(about::closeness)
    }

    private fun set(site: WebSite, state: ScanState) = _states.update { it + (site.id to state) }

    private class Link(val url: String, val depth: Int, val score: Int)

    companion object {
        private const val TAG = "SiteScanner"
        private const val MAX_PAGES = 80
        private const val MAX_DEPTH = 4
        private const val MAX_REFUSALS = 5
        private const val MAX_PDFS = 300
        private const val MAX_PDF = 200_000_000L
        private const val MIN_FREE_SPACE = 1_000_000_000L

        /** Between requests, to be a polite visitor. */
        private const val PAUSE = 400L

        private val FILES = Regex("""\.(jpe?g|png|gif|webp|svg|zip|rar|exe|mp[34]|avi|mov|docx?|xlsx?|css|js|ico)$""", RegexOption.IGNORE_CASE)

        private fun isFile(url: URI) = FILES.containsMatchIn(url.path.orEmpty())
        private fun isPdf(url: URI) = url.path.orEmpty().endsWith(".pdf", ignoreCase = true)
        private fun path(url: URI) = url.rawPath.orEmpty().ifEmpty { "/" } + url.rawQuery?.let { "?$it" }.orEmpty()

        /** The same page with and without www, https or a final slash. */
        private fun key(url: String) = url.substringAfter("://").removePrefix("www.").trimEnd('/')

        private fun domain(url: URI) = url.host.orEmpty().lowercase().removePrefix("www.")

        fun sameSite(start: URI, other: URI) = domain(other) == domain(start) || domain(other).endsWith(".${domain(start)}")

        private fun allowed(robots: Robots, start: URI, file: URI) = !sameSite(start, file) || robots.allows(path(file))

        private fun fileName(url: String): String =
            java.net.URLDecoder.decode(url.substringBefore('?').substringAfterLast('/').replace("+", "%2B"), "UTF-8")
                .replace(Regex("\\.pdf$", RegexOption.IGNORE_CASE), "").replace(Regex("[_-]+"), " ").trim()

        /** The link's own words, unless they only say "download". */
        fun titleOf(linkText: String, url: String): String {
            val text = linkText.replace(Regex("\\s+"), " ").trim()
            val says = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in EMPTY_WORDS }
            val name = runCatching { fileName(url) }.getOrDefault("")
            return (if (says.isEmpty()) name.ifEmpty { text } else text).ifEmpty { "Document" }.take(120)
        }

        private val EMPTY_WORDS = setOf("pdf", "download", "here", "click", "view", "open", "file", "the", "télécharger", "ici", "voir", "herunterladen")
    }
}
