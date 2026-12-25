package com.carangels.app.web

import android.content.Context
import android.util.Log
import com.carangels.app.R
import com.carangels.app.UserException
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.DocumentLimitException
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.SiteFile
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
    /** @param files how many PDFs, videos and pictures the pages link to so far */
    data class Reading(val pages: Int, val files: Int) : ScanState
    data object Choosing : ScanState

    /**
     * The list is ready for the owner.
     *
     * @param suitable technical files on the website, of which the best [listed] are shown
     * @param embedded videos that can only be watched on YouTube or Vimeo
     */
    data class Found(val listed: Int, val suitable: Int, val embedded: Int) : ScanState
    data class Importing(val done: Int, val total: Int) : ScanState
    data class Imported(val added: Int, val failed: Int, val garageFull: Boolean) : ScanState
    data class Failed(val reason: Throwable) : ScanState
    data object Refused : ScanState

    val isRunning get() = this is Reading || this is Choosing || this is Importing
}

/**
 * Goes through a website for technical PDFs, videos and pictures, and lists the best ones. The owner then chooses what
 * to import. Both steps continue when the owner leaves the screen, and stop when Android closes the app. A scan is only
 * used up when its list has at least one file.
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

    fun start(site: WebSite) {
        if (store.siteScans.value > 0) run(site, ScanState.Reading(0, 0)) { scan(site) }
    }

    /** Copies the chosen files of a finished scan into the car's documents. */
    fun import(site: WebSite, files: List<SiteFile>) {
        if (files.isNotEmpty()) run(site, ScanState.Importing(0, files.size)) { addAll(site, files) }
    }

    fun cancel(site: WebSite) {
        jobs.remove(site.id)?.cancel()
    }

    /** One at a time over all websites, so the last remaining scan cannot be used twice. */
    private fun run(site: WebSite, first: ScanState, work: suspend () -> Unit) {
        if (_states.value.values.any { it.isRunning }) return
        set(site, first)
        jobs[site.id] = scope.launch(Dispatchers.IO) {
            try {
                work()
            } catch (e: CancellationException) {
                _states.update { it - site.id }
                throw e
            } catch (e: Exception) { // Websites can fail in any way.
                Log.w(TAG, "Stopped", e)
                set(site, ScanState.Failed(e))
            }
        }
    }

    private suspend fun scan(site: WebSite) {
        val car = garage.car(site.carId) ?: return
        val crawl = crawl(site) ?: return set(site, ScanState.Refused)
        set(site, ScanState.Choosing)
        val fresh = crawl.files.filterNot { garage.hasDocumentFrom(site.carId, it.url) }
        val about = FileChoice(car)
        val (pdfs, others) = fresh.partition { it.kind == DocumentKind.PDF }
        val documents = choosePdfs(pdfs, car, about).sortedWith(about.bestFirst)
        val media = others.filter(about::isWanted).sortedWith(about.bestFirst)

        // A few places are kept for videos and pictures, or a site with many PDFs would never show them.
        val mediaPlaces = maxOf(MEDIA_PLACES, MAX_LISTED - documents.size)
        val listedMedia = firstAvailable(media, mediaPlaces)
        val listed = firstAvailable(documents, MAX_LISTED - listedMedia.size) + listedMedia
        garage.saveScan(site, listed.mapIndexed { index, (file, size) -> SiteFile(site.id, file.url, index, file.title, file.kind, file.page, size) })
        if (listed.isNotEmpty()) store.useSiteScan()
        set(site, ScanState.Found(listed.size, documents.size + media.size, crawl.embedded))
    }

    /** The first [count] files that exist, with their size when the website tells it. */
    private suspend fun firstAvailable(files: List<FoundFile>, count: Int): List<Pair<FoundFile, Long?>> {
        val available = mutableListOf<Pair<FoundFile, Long?>>()
        for (file in files.take(count * 2)) {
            if (available.size == count) break
            delay(PAUSE)
            try {
                val size = fetcher.sizeOf(file.url, file.kind)
                val tooSmall = file.kind == DocumentKind.IMAGE && size != null && size < MIN_PICTURE
                if (!tooSmall && (size ?: 0) <= MAX_FILE) available += file to size
            } catch (e: IOException) {
                Log.i(TAG, "Left out a file: ${e.message}")
            }
        }
        return available
    }

    private suspend fun addAll(site: WebSite, files: List<SiteFile>) {
        var added = 0
        var failed = 0
        for ((index, file) in files.withIndex()) {
            set(site, ScanState.Importing(index, files.size))
            if (context.filesDir.usableSpace < MIN_FREE_SPACE) throw UserException("Too little free storage", R.string.problem_storage)
            try {
                garage.addFromWeb(site.carId, file) { fetcher.download(file.url, file.kind, it, MAX_FILE) }
                added++
            } catch (_: DocumentLimitException) {
                return set(site, ScanState.Imported(added, failed, garageFull = true))
            } catch (e: IOException) {
                Log.i(TAG, "Skipped a file: ${e.message}")
                failed++
            }
            currentCoroutineContext().ensureActive()
            delay(PAUSE)
        }
        set(site, ScanState.Imported(added, failed, garageFull = false))
    }

    private class Crawl(val files: List<FoundFile>, val embedded: Int)

    /** Every file the website links to, or null when its robots.txt does not allow programs. */
    private suspend fun crawl(site: WebSite): Crawl? {
        val first = fetchFirst(site.url)
        if (first.contentType.startsWith("application/pdf")) {
            return Crawl(listOf(FoundFile(first.url, PageFiles.fileName(first.url), "", DocumentKind.PDF)), 0)
        }
        val start = URI(first.url)
        val robots = robotsOf(start)
        if (!robots.allows(path(start))) return null

        val seen = mutableSetOf(key(first.url))
        // Pages that mention manuals or maintenance come first, then those closest to the start.
        val queue = PriorityQueue(compareBy<Link> { -it.score }.thenBy { it.depth })
        val files = linkedMapOf<String, FoundFile>()
        val embedded = mutableSetOf<String>()
        var pages = 0
        var requests = 1
        var refusals = 0
        var page: Fetched? = first
        var depth = 0
        while (true) {
            if (page?.isHtml == true) {
                pages++
                val html = page.html()
                embedded += PageFiles.embeddedVideos(html)
                for (file in PageFiles.on(html)) {
                    if (files.size < MAX_FILES && allowed(robots, start, URI(file.url))) files.putIfAbsent(key(file.url), file)
                }
                for (link in html.select("a[href]")) {
                    val url = link.absUrl("href").substringBefore('#')
                    val target = runCatching { URI(url) }.getOrNull() ?: continue
                    val isPage = (target.scheme == "http" || target.scheme == "https") && PageFiles.kindOf(target) == null && !isOtherFile(target)
                    if (isPage && depth < MAX_DEPTH && sameSite(start, target) && robots.allows(path(target)) && seen.add(key(url))) {
                        queue += Link(url, depth + 1, FileChoice.score("${link.text()} ${target.path}"))
                    }
                }
            }
            set(site, ScanState.Reading(pages, files.size))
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
        return Crawl(files.values.toList(), embedded.size)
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

    /** Clear cases go by their words. The assistant decides about the rest when a model is loaded and places are left. */
    private suspend fun choosePdfs(pdfs: List<FoundFile>, car: Car, about: FileChoice): List<FoundFile> {
        val (sure, others) = pdfs.partition(about::isWanted)
        if (sure.size >= MAX_LISTED || llm.state.value !is EngineState.Ready) return sure
        val picked = others.filterNot(about::isUnwanted).sortedWith(about.bestFirst).take(MAX_ASKED).chunked(12).flatMap { batch ->
            val answer = llm.answer(FileChoice.INSTRUCTIONS, FileChoice.question(car, batch))
            FileChoice.numbers(answer, batch.size).map { batch[it] }
        }
        return sure + picked
    }

    private fun set(site: WebSite, state: ScanState) = _states.update { it + (site.id to state) }

    private class Link(val url: String, val depth: Int, val score: Int)

    companion object {
        private const val TAG = "SiteScanner"
        private const val MAX_PAGES = 80
        private const val MAX_DEPTH = 4
        private const val MAX_REFUSALS = 5
        private const val MAX_FILES = 2_000
        private const val MAX_ASKED = 60
        private const val MAX_FILE = 200_000_000L
        private const val MIN_PICTURE = 15_000L
        private const val MIN_FREE_SPACE = 1_000_000_000L

        /** How many files the owner can choose from. */
        const val MAX_LISTED = 20

        /** Places in the list kept for videos and pictures. */
        private const val MEDIA_PLACES = 5

        /** Between requests, to be a polite visitor. */
        private const val PAUSE = 400L

        private val OTHER_FILES = Regex("""\.(gif|svg|zip|rar|exe|mp3|avi|docx?|xlsx?|css|js|ico)$""", RegexOption.IGNORE_CASE)

        private fun isOtherFile(url: URI) = OTHER_FILES.containsMatchIn(url.path.orEmpty())
        private fun path(url: URI) = url.rawPath.orEmpty().ifEmpty { "/" } + url.rawQuery?.let { "?$it" }.orEmpty()

        /** The same page with and without www, https or a final slash. */
        private fun key(url: String) = url.substringAfter("://").removePrefix("www.").trimEnd('/')

        private fun domain(url: URI) = url.host.orEmpty().lowercase().removePrefix("www.")

        fun sameSite(start: URI, other: URI) = domain(other) == domain(start) || domain(other).endsWith(".${domain(start)}")

        private fun allowed(robots: Robots, start: URI, file: URI) = !sameSite(start, file) || robots.allows(path(file))
    }
}
