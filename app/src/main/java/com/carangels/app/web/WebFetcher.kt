package com.carangels.app.web

import com.carangels.app.R
import com.carangels.app.UserException
import com.carangels.app.data.DocumentKind
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/** The server refuses or cannot answer right now, although the phone is online. */
class WebBusyException(host: String, code: Int) : UserException("$host answered $code", R.string.problem_site_busy, host, code)

class Fetched(val url: String, val contentType: String, val body: ByteArray) {
    val isHtml get() = contentType.startsWith("text/html") || contentType.startsWith("application/xhtml")

    fun html(): Document = Jsoup.parse(body.inputStream(), charset(), url)

    private fun charset(): String? = Regex("charset=\"?([\\w-]+)", RegexOption.IGNORE_CASE).find(contentType)?.groupValues?.get(1)
        ?.takeIf { runCatching { charset(it) }.isSuccess }
}

/** Plain web requests with limits on size and time. Call from a background thread. */
class WebFetcher {
    /** Reads up to [maxBytes]; a longer page is cut. */
    fun get(url: String, maxBytes: Int = 2_000_000): Fetched = open(url) { connection, input ->
        val out = ByteArrayOutputStream()
        copy(input, out, maxBytes.toLong())
        Fetched(connection.url.toString(), connection.contentType.orEmpty().lowercase(), out.toByteArray())
    }

    /** Sends a question in JSON to a service made for programs. */
    fun post(url: String, json: String): Fetched = open(url, method = "POST", json) { connection, input ->
        val out = ByteArrayOutputStream()
        if (!copy(input, out, 1_000_000)) throw tooLarge()
        Fetched(connection.url.toString(), connection.contentType.orEmpty().lowercase(), out.toByteArray())
    }

    /** @throws IOException when the address holds something else, or more than [maxBytes] */
    fun download(url: String, kind: DocumentKind, target: File, maxBytes: Long) = open(url) { connection, input ->
        if (connection.contentLengthLong > maxBytes) throw tooLarge()
        if (!matches(kind, connection.contentType)) throw wrongKind(url)
        target.outputStream().use { if (!copy(input, it, maxBytes)) throw tooLarge() }
        if (kind != DocumentKind.PDF) return@open
        val start = target.inputStream().use { file -> ByteArray(1024).let { String(it, 0, file.read(it).coerceAtLeast(0), Charsets.ISO_8859_1) } }
        if ("%PDF" !in start) throw wrongKind(url)
    }

    /**
     * Asks for the size of a file without downloading it.
     *
     * @return null when the website does not tell. The file can still be there.
     * @throws UserException when there is no such file at the address
     */
    fun sizeOf(url: String, kind: DocumentKind): Long? = try {
        open(url, method = "HEAD") { connection, _ ->
            if (!matches(kind, connection.contentType)) throw wrongKind(url)
            connection.contentLengthLong.takeIf { it > 0 }
        }
    } catch (_: WebBusyException) { // Some servers only refuse this kind of request.
        null
    }

    /** Websites that lost a file often answer with an ordinary page. A missing or general type can still be right. */
    private fun matches(kind: DocumentKind, contentType: String?): Boolean {
        val type = contentType.orEmpty().lowercase()
        return when {
            type.isEmpty() || type.startsWith("application/octet-stream") || type.startsWith("binary/") -> true
            kind == DocumentKind.PDF -> "pdf" in type
            kind == DocumentKind.IMAGE -> type.startsWith("image/")
            else -> type.startsWith("video/") || type.startsWith("application/mp4")
        }
    }

    private fun tooLarge() = UserException("The file is too large", R.string.problem_too_large)

    private fun wrongKind(url: String) = UserException("Another kind of file than expected: $url", R.string.problem_wrong_file)

    private fun <T> open(address: String, method: String = "GET", json: String? = null, read: (HttpURLConnection, InputStream) -> T): T {
        var url = URL(address)
        // Followed by hand, because Java never follows a redirect between http and https.
        repeat(MAX_REDIRECTS) {
            if (url.protocol != "http" && url.protocol != "https") throw IOException("Not a web address")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.setRequestProperty("Accept-Language", "${Locale.getDefault().language},en;q=0.7")
                json?.let {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { out -> out.write(it.toByteArray()) }
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    url = URL(url, connection.getHeaderField("Location") ?: throw missing(url))
                    return@repeat
                }
                if (code == 202 || code == 403 || code == 405 || code == 429 || code >= 500) throw WebBusyException(url.host, code)
                if (code != 200) throw missing(url)
                return connection.inputStream.use { read(connection, it) }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private fun missing(url: URL) = UserException("Nothing at $url", R.string.problem_no_page)

    /** Returns false when it stopped at [limit]. */
    private fun copy(input: InputStream, out: OutputStream, limit: Long): Boolean {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return true
            val fits = minOf(count.toLong(), limit - total).toInt()
            out.write(buffer, 0, fits)
            total += fits
            if (fits < count) return false
        }
    }

    companion object {
        const val USER_AGENT = "CarAngels (Android app)"
        private const val MAX_REDIRECTS = 6

        /** Turns what an owner types into a full address, or null when it cannot be one. */
        fun address(typed: String): String? {
            val text = typed.trim()
            if (text.isEmpty() || text.any(Char::isWhitespace)) return null
            val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
            if (uri.host?.contains('.') != true) return null
            return uri.toString()
        }
    }
}
