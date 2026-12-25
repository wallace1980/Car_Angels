package com.carangels.app.data

import android.net.Uri
import android.text.Html
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

/** A real photo of the same car model. [credit] must be shown wherever the photo is large. */
class FoundPhoto(val jpeg: ByteArray, val credit: String)

/** Wikimedia is overloaded or asks to slow down: the phone's connection is fine. */
class PhotosBusyException(message: String) : IOException(message)

/** Finds freely licensed photos on Wikimedia Commons. Only make, model and year leave the phone. */
class CarPhotoFinder {
    suspend fun find(make: String, model: String, year: Int?): List<FoundPhoto> = withContext(Dispatchers.IO) {
        val name = "$make $model"
        val results = try {
            year?.let { search("$it $name") }.orEmpty().ifEmpty { search(name) }
        } catch (e: PhotosBusyException) {
            // The search is often overloaded, while its categories still answer.
            Log.w(TAG, "Photo search is busy, using categories: ${e.message}")
            emptyList()
        }.ifEmpty { browse(make, model, year) }

        coroutineScope {
            results.take(MAX_PHOTOS)
                .map { (url, credit) -> async { runCatching { FoundPhoto(get(url), credit) }.getOrNull() } }
                .awaitAll()
                .filterNotNull()
        }
    }

    /** Picture address and credit, best match first. */
    private fun search(query: String): List<Pair<String, String>> = pictures(
        "generator" to "search",
        "gsrnamespace" to "6",
        "gsrlimit" to "20",
        "gsrsearch" to "$query filetype:bitmap",
    ).map { it.address to it.credit }

    /** Photos from the categories named after the car, those that mention its year first. */
    private fun browse(make: String, model: String, year: Int?): List<Pair<String, String>> {
        val name = "$make $model"
        val categories = categoriesByPrefix(name).ifEmpty { categoriesByGuess(name) }
        val found = mutableListOf<Picture>()
        for (category in categories.take(MAX_CATEGORIES)) {
            found += pictures(
                "generator" to "categorymembers",
                "gcmtitle" to "Category:$category",
                "gcmtype" to "file",
                "gcmlimit" to "50",
            )
            if (found.size >= MAX_PHOTOS) break
        }
        return found.distinctBy { it.address }
            .sortedByDescending { year != null && year.toString() in it.title }
            .map { it.address to it.credit }
    }

    private fun categoriesByPrefix(name: String): List<String> {
        val answer = ask(
            "action" to "query",
            "list" to "allcategories",
            "acprefix" to name.split(' ').joinToString(" ") { word -> word.replaceFirstChar(Char::uppercase) },
            "acprop" to "size",
            "acmin" to "1",
            "aclimit" to "50",
        )
        val found = answer.optJSONObject("query")?.optJSONArray("allcategories") ?: return emptyList()
        return (0 until found.length()).map(found::getJSONObject)
            .filter { it.optInt("files") > 0 }
            .map { it.getString("category") }
            .filter { isCategoryOf(it, name) }
    }

    /** Forgives missing accents and capitals, which the prefix list does not. */
    private fun categoriesByGuess(name: String): List<String> {
        val answer = JSONArray(String(get(address("action" to "opensearch", "namespace" to "14", "limit" to "20", "search" to name))))
        val found = answer.optJSONArray(1) ?: return emptyList()
        return (0 until found.length()).map { found.getString(it).substringAfter(':') }.filter { isCategoryOf(it, name) }
    }

    private class Picture(val title: String, val address: String, val credit: String)

    private fun pictures(vararg generator: Pair<String, String>): List<Picture> {
        val answer = ask(
            "action" to "query",
            *generator,
            "prop" to "imageinfo",
            "iiprop" to "url|mime|extmetadata",
            "iiurlwidth" to "960",
            "iiextmetadatafilter" to "Artist|LicenseShortName",
        )
        val pages = answer.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until pages.length()).map(pages::getJSONObject)
            .sortedBy { it.optInt("index") }
            .filterNot { DETAIL.containsMatchIn(it.getString("title")) }
            .mapNotNull { page ->
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
                if (info.optString("mime") != "image/jpeg") return@mapNotNull null
                val meta = info.optJSONObject("extmetadata")
                fun meta(key: String) = meta?.optJSONObject(key)?.optString("value").orEmpty()
                val author = Html.fromHtml(meta("Artist"), Html.FROM_HTML_MODE_COMPACT).toString().trim()
                Picture(page.getString("title"), info.getString("thumburl"), listOf(author, meta("LicenseShortName"), "Wikimedia Commons").filter { it.isNotBlank() }.joinToString())
            }
    }

    private fun ask(vararg parameters: Pair<String, String>): JSONObject {
        val answer = JSONObject(String(get(address("formatversion" to "2", *parameters))))
        answer.optJSONObject("error")?.let { throw PhotosBusyException(it.optString("info")) }
        return answer
    }

    private fun address(vararg parameters: Pair<String, String>): String =
        Uri.parse("https://commons.wikimedia.org/w/api.php").buildUpon()
            .appendQueryParameter("format", "json")
            .apply { parameters.forEach { (name, value) -> appendQueryParameter(name, value) } }
            .build().toString()

    private fun get(address: String): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", "CarAngels (Android app)")
            val code = connection.responseCode
            if (code == 429 || code >= 500) throw PhotosBusyException("Wikimedia Commons answered $code")
            if (code != 200) throw IOException("Wikimedia Commons answered $code")
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TAG = "CarPhotoFinder"
        private const val MAX_PHOTOS = 6
        private const val MAX_CATEGORIES = 3

        /** Photos of a part of the car, which make a poor stamp. */
        private val DETAIL = Regex("""\b(dash|dashboard|interior|cockpit|engine|motor|badge|logo|emblem|wheel|seats?|advert\w*|brochure)\b""", RegexOption.IGNORE_CASE)

        /** "Porsche 911 T 2.2" is a "porsche 911 t"; "Porsche 911 Turbo" is not. */
        fun isCategoryOf(category: String, name: String): Boolean {
            val plainCategory = plain(category)
            val plainName = plain(name)
            return plainCategory.startsWith(plainName) && plainCategory.getOrNull(plainName.length)?.isLetterOrDigit() != true
        }

        private fun plain(text: String) =
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()
    }
}
