package com.carangels.app.ai

import java.io.File
import java.security.MessageDigest
import java.util.Properties

/**
 * The model files on disk, and which version each one is.
 *
 * A new version can need a newer app than this one, and nobody knows before it runs. The version it replaces therefore
 * stays as `.previous` until the new one has started once. When it does not start, [reject] brings the old one back.
 *
 * @param cache where the model runtime keeps its prepared weights, hundreds of megabytes for each model
 * @param appVersion a rejected version gets another chance with the next version of the app
 */
class ModelFiles(private val folder: File, private val cache: File, private val appVersion: Int) {
    private val notesFile = File(folder, "versions.properties")
    private val notes = Properties().apply { if (notesFile.exists()) notesFile.inputStream().use(::load) }

    /** @param proven true when this file has started on this phone, or was there before the app kept notes */
    private data class Known(val sha256: String, val length: Long, val modified: Long, val proven: Boolean)

    fun list(): List<File> = folder.listFiles { file -> file.name.endsWith(EXTENSION) }.orEmpty().sortedBy { it.name }

    val usableSpace get() = folder.usableSpace

    fun file(name: String) = File(folder, name)

    /** Where a download or import is written until it is complete. */
    fun partial(name: String) = File(folder, "$name.partial")

    private fun previous(name: String) = File(folder, "$name.previous")

    /** With the previous version, as long as that is kept. */
    fun storage(model: File): Long = model.length() + previous(model.name).length()

    /** The checksum of an installed model. It takes some seconds the first time for a file the app did not download. */
    fun sha256(model: File): String {
        known(model)?.let { return it.sha256 }
        val length = model.length()
        val modified = model.lastModified()
        val sha256 = checksum(model)
        if (model.length() == length && model.lastModified() == modified) note(model.name, Known(sha256, length, modified, proven = true))
        return sha256
    }

    /** Puts a finished and checked download in place. */
    @Synchronized
    fun install(name: String, sha256: String): Boolean {
        val current = file(name)
        val previous = previous(name)
        if (current.exists()) {
            // A version that never started is not worth keeping. The one before it is.
            val kept = if (previous.exists() && !isProven(current)) current.delete() else {
                previous.delete()
                write { notes.getProperty(name)?.let { setProperty(previous.name, it) } ?: remove(previous.name) }
                current.renameTo(previous)
            }
            if (!kept) return false
        }
        if (!partial(name).renameTo(current)) {
            previous.renameTo(current)
            return false
        }
        forgetPrepared(name)
        note(name, Known(sha256, current.length(), current.lastModified(), proven = false))
        return true
    }

    fun isProven(model: File) = known(model)?.proven ?: true

    /** Call before a model starts. If the app does not survive it, [recover] knows which one it was. */
    fun beginStart(model: File) {
        if (!isProven(model)) write { setProperty(STARTING, model.name) }
    }

    fun endStart() {
        if (notes.containsKey(STARTING)) write { remove(STARTING) }
    }

    /** The model started, so the version before it can go. */
    @Synchronized
    fun accept(model: File) {
        val known = known(model) ?: return
        if (known.proven) return
        note(model.name, known.copy(proven = true))
        previous(model.name).delete()
        write { remove(previous(model.name).name) }
    }

    /**
     * The model did not start. Does nothing for a model that worked before.
     *
     * @return true when the previous version is back in its place
     */
    @Synchronized
    fun reject(model: File): Boolean {
        val known = known(model) ?: return false
        if (known.proven) return false
        write { setProperty(REJECTED, (rejectedNow() + known.sha256).joinToString(",") { "$it@$appVersion" }) }
        val previous = previous(model.name)
        if (!previous.exists() || !previous.renameTo(model)) return false
        forgetPrepared(model.name)
        // Without a note its checksum is worked out again when it is needed.
        write { (remove(previous.name) as String?)?.let { setProperty(model.name, it) } ?: remove(model.name) }
        return true
    }

    /** Call when the app starts. @return true when a model had closed the app and was therefore rejected */
    fun recover(): Boolean {
        val name = notes.getProperty(STARTING) ?: return false
        write { remove(STARTING) }
        reject(file(name))
        return true
    }

    fun isRejected(sha256: String) = sha256 in rejectedNow()

    /** Lets the owner try the rejected versions again. */
    fun forgetRejections() = write { remove(REJECTED) }

    @Synchronized
    private fun rejectedNow(): Set<String> = notes.getProperty(REJECTED).orEmpty().split(',')
        .filter { it.endsWith("@$appVersion") }.map { it.substringBefore('@') }.toSet()

    @Synchronized
    fun delete(name: String) {
        listOf(file(name), previous(name), partial(name)).forEach(File::delete)
        forgetPrepared(name)
        write { remove(name); remove(previous(name).name) }
    }

    /**
     * Deletes the prepared weights of a model. Needed each time its file is replaced: the runtime names them after the
     * date and size of the file, but until the app closes it remembers those of the first file it saw under a name. It
     * would then run a new model with the weights of the old one.
     */
    fun forgetPrepared(name: String) {
        cache.listFiles { file -> file.isFile && file.name.startsWith("${name}_") }?.forEach(File::delete)
    }

    /** Frees what the runtime prepared for files that are gone. Call before a model starts. */
    fun cleanCache() {
        val installed = list().associateBy { it.name }
        cache.listFiles { file -> file.isFile && "${EXTENSION}_" in file.name }?.forEach { file ->
            val model = installed[file.name.substringBefore("${EXTENSION}_") + EXTENSION]
            val made = PREPARED.find(file.name)?.destructured?.let { (seconds, size) -> seconds.toLong() to size.toLong() }
            if (model == null || (made != null && made != model.lastModified() / 1000 to model.length())) file.delete()
        }
    }

    /** Null when nothing is known, or when another file took its place, for example one copied in from a computer. */
    @Synchronized
    private fun known(model: File): Known? {
        val parts = notes.getProperty(model.name)?.split('|')?.takeIf { it.size == 4 } ?: return null
        val known = Known(parts[0], parts[1].toLong(), parts[2].toLong(), parts[3].toBoolean())
        return known.takeIf { it.length == model.length() && it.modified == model.lastModified() }
    }

    private fun note(name: String, known: Known) = write { setProperty(name, with(known) { "$sha256|$length|$modified|$proven" }) }

    @Synchronized
    private fun write(change: Properties.() -> Unit) {
        notes.change()
        notesFile.outputStream().use { notes.store(it, null) }
    }

    companion object {
        const val EXTENSION = ".litertlm"

        /** The date in seconds and the size of the model file. */
        private val PREPARED = Regex("""_(\d+)_(\d+)\.xnnpack_cache$""")
        private const val STARTING = "starting"
        private const val REJECTED = "rejected"

        fun checksum(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 20)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
