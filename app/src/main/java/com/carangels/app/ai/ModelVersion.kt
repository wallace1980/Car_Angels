package com.carangels.app.ai

import com.carangels.app.UserException
import com.carangels.app.web.WebBusyException
import com.carangels.app.web.WebFetcher
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * One published version of a model file.
 *
 * @param revision the commit on Hugging Face that holds exactly this file
 * @param published when it appeared, in milliseconds, or null when not known
 */
data class ModelVersion(val sha256: String, val bytes: Long, val revision: String, val published: Long?) {
    /** One line for storage. [parse] reads it back. */
    override fun toString() = listOf(sha256, bytes, revision, published ?: "").joinToString("|")

    companion object {
        fun parse(line: String?): ModelVersion? {
            val parts = line?.split('|') ?: return null
            if (parts.size != 4) return null
            return ModelVersion(parts[0], parts[1].toLongOrNull() ?: return null, parts[2], parts[3].toLongOrNull())
        }
    }
}

/** Asks Hugging Face which version of a model file is the newest. The request only names the model. */
class ModelRegistry(private val fetcher: WebFetcher) {
    /**
     * Call from a background thread.
     *
     * @return null when the publisher removed the file or gave it another name
     */
    fun newest(model: CatalogModel): ModelVersion? {
        val question = JSONObject().put("paths", JSONArray().put(model.fileName)).put("expand", true)
        val answer = try {
            fetcher.post("https://huggingface.co/api/models/${CatalogModel.PUBLISHER}/${model.repository}/paths-info/main", question.toString())
        } catch (e: WebBusyException) {
            throw e
        } catch (_: UserException) { // The whole page is gone.
            return null
        }
        return read(answer.body.decodeToString(), model.fileName)
    }

    companion object {
        /**
         * Compares files, not pages: publishers often change only the description of a model, and that is no reason to
         * download gigabytes again.
         */
        fun read(json: String, fileName: String): ModelVersion? {
            val files = JSONArray(json)
            val file = (0 until files.length()).map(files::getJSONObject).find { it.getString("path") == fileName } ?: return null
            val content = file.optJSONObject("lfs") ?: return null
            val commit = file.getJSONObject("lastCommit")
            return ModelVersion(
                sha256 = content.getString("oid"),
                bytes = content.getLong("size"),
                revision = commit.getString("id"),
                published = runCatching { Instant.parse(commit.getString("date")).toEpochMilli() }.getOrNull(),
            )
        }
    }
}
