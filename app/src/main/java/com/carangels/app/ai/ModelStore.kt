package com.carangels.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.edit
import com.carangels.app.BuildConfig
import com.carangels.app.R
import com.carangels.app.UserException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DownloadState {
    /** @param waiting true when Android paused it, usually until Wi-Fi is back */
    data class Running(val percent: Int, val waiting: Boolean) : DownloadState
    data object Checking : DownloadState
    data class Failed(val reason: Throwable) : DownloadState
}

/**
 * The .litertlm files on this phone. Models are shared by all cars because each one can weigh gigabytes.
 *
 * Android's DownloadManager does the downloading, so it continues when the app is closed and resumes after a lost
 * connection. It can only write to the app's external folder, which is why models live there. No other app can read it.
 */
class ModelStore(private val context: Context, private val scope: CoroutineScope) {
    val files = ModelFiles(checkNotNull(context.getExternalFilesDir("models")), context.cacheDir, BuildConfig.VERSION_CODE)
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    /** The version each running download fetches, by file name. */
    private val targets = context.getSharedPreferences("download_versions", Context.MODE_PRIVATE)
    private var watcher: Job? = null

    private val _models = MutableStateFlow(files.list())
    val models: StateFlow<List<File>> = _models.asStateFlow()

    /** By file name. Finished downloads leave this map and appear in [models]. */
    private val _downloads = MutableStateFlow(emptyMap<String, DownloadState>())
    val downloads: StateFlow<Map<String, DownloadState>> = _downloads.asStateFlow()

    /** An installed model that was just replaced by another version. */
    private val _replaced = MutableSharedFlow<File>(extraBufferCapacity = 8)
    val replaced: SharedFlow<File> = _replaced.asSharedFlow()

    init {
        files.cleanCache()
        watch() // Picks up downloads that continued while the app was closed.
    }

    fun refresh() {
        _models.value = files.list()
    }

    /** Fetches [version]. An installed version stays usable until the new one is complete. */
    fun download(model: CatalogModel, version: ModelVersion, wifiOnly: Boolean) {
        if (model.fileName in prefs.all) return
        val target = files.partial(model.fileName)
        target.delete()
        // Android reserves the space of a download only when it starts, so the ones still waiting count in full.
        val promised = prefs.all.keys.sumOf { (target(it)?.bytes ?: 0) - files.partial(it).length() }.coerceAtLeast(0)
        if (files.usableSpace - promised < version.bytes + SPARE_STORAGE) {
            _downloads.update { it + (model.fileName to DownloadState.Failed(noStorage())) }
            return
        }
        val id = manager.enqueue(
            DownloadManager.Request(Uri.parse(model.url(version)))
                .setTitle(model.name)
                .setDescription(context.getString(R.string.app_name))
                .setAllowedOverMetered(!wifiOnly)
                .setDestinationUri(Uri.fromFile(target)),
        )
        targets.edit(commit = true) { putString(model.fileName, version.toString()) }
        prefs.edit { putLong(model.fileName, id) }
        _downloads.update { it + (model.fileName to DownloadState.Running(0, waiting = false)) }
        watch()
    }

    /** The version a download fetches. One that began before the app kept this is the version the app was made with. */
    private fun target(fileName: String): ModelVersion? =
        ModelVersion.parse(targets.getString(fileName, null)) ?: ModelCatalog.byFile(fileName)?.tested

    fun cancelDownload(model: CatalogModel) {
        val id = prefs.getLong(model.fileName, -1)
        prefs.edit(commit = true) { remove(model.fileName) }
        if (id >= 0) manager.remove(id)
        files.partial(model.fileName).delete()
        _downloads.update { it - model.fileName }
    }

    private fun watch() {
        if (watcher?.isActive == true) return
        watcher = scope.launch(Dispatchers.IO) {
            while (true) {
                val active = prefs.all.keys.toList()
                if (active.isEmpty()) break
                active.forEach { check(it) }
                delay(700)
            }
        }
    }

    private fun check(fileName: String) {
        val id = prefs.getLong(fileName, -1)
        if (id < 0) return
        val cursor = manager.query(DownloadManager.Query().setFilterById(id))
        cursor.use {
            if (!it.moveToFirst()) return fail(fileName, UserException("Cancelled", R.string.models_cancelled))
            fun value(column: String) = it.getLong(it.getColumnIndexOrThrow(column))
            when (value(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> finish(fileName)
                DownloadManager.STATUS_FAILED ->
                    value(DownloadManager.COLUMN_REASON).let { fail(fileName, UserException("Error $it", R.string.models_failed_code, it)) }
                else -> {
                    val size = target(fileName)?.bytes ?: return
                    val percent = (value(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).coerceAtLeast(0) * 100 / size).toInt()
                    val waiting = value(DownloadManager.COLUMN_STATUS).toInt() == DownloadManager.STATUS_PAUSED
                    if (fileName in prefs.all) _downloads.update { all -> all + (fileName to DownloadState.Running(percent, waiting)) }
                }
            }
        }
    }

    private fun finish(fileName: String) {
        _downloads.update { it + (fileName to DownloadState.Checking) }
        val sha256 = ModelFiles.checksum(files.partial(fileName))
        if (sha256 != target(fileName)?.sha256) return fail(fileName, UserException("Damaged", R.string.models_damaged))
        val isUpdate = files.file(fileName).exists()
        if (!files.install(fileName, sha256)) return fail(fileName, UserException("Not saved", R.string.models_not_saved))
        val id = prefs.getLong(fileName, -1)
        prefs.edit(commit = true) { remove(fileName) }
        manager.remove(id) // Forgets the record. The file has a new name by now, so it stays.
        _downloads.update { it - fileName }
        refresh()
        if (isUpdate) _replaced.tryEmit(files.file(fileName))
    }

    private fun fail(fileName: String, reason: UserException) {
        Log.w(TAG, "$fileName: ${reason.message}")
        val id = prefs.getLong(fileName, -1)
        prefs.edit(commit = true) { remove(fileName) }
        manager.remove(id)
        files.partial(fileName).delete()
        _downloads.update { it + (fileName to DownloadState.Failed(reason)) }
    }

    /** Copies in a model file the user already has. */
    suspend fun import(source: Uri, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (name, size) = resolver.query(source, null, null, null, null)?.use {
            it.moveToFirst()
            it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) to
                it.getLong(it.getColumnIndexOrThrow(OpenableColumns.SIZE))
        } ?: throw UserException("Unreadable", R.string.problem_unreadable)
        if (!name.endsWith(ModelFiles.EXTENSION)) throw UserException("Not a model", R.string.problem_not_model, name, ModelFiles.EXTENSION)
        if (size + SPARE_STORAGE > files.usableSpace) throw noStorage()

        // Copied under a temporary name so an interrupted import never looks like a usable model.
        val partial = files.partial("import")
        try {
            val input = resolver.openInputStream(source) ?: throw UserException("Unreadable", R.string.problem_unreadable)
            input.use { from ->
                partial.outputStream().use { to ->
                    val buffer = ByteArray(1 shl 20)
                    var copied = 0L
                    while (true) {
                        ensureActive()
                        val read = from.read(buffer)
                        if (read < 0) break
                        to.write(buffer, 0, read)
                        copied += read
                        if (size > 0) onProgress((copied * 100 / size).toInt())
                    }
                }
            }
            if (!partial.renameTo(files.file(File(name).name))) throw UserException("Not saved", R.string.models_not_saved)
            files.forgetPrepared(File(name).name)
        } finally {
            partial.delete()
        }
        refresh()
    }

    suspend fun delete(model: File) = withContext(Dispatchers.IO) {
        ModelCatalog.byFile(model.name)?.let(::cancelDownload)
        files.delete(model.name)
        refresh()
    }

    private fun noStorage() = UserException("Too little storage", R.string.models_no_storage)

    private companion object {
        const val TAG = "ModelStore"

        /** Left free so the phone keeps working normally. */
        const val SPARE_STORAGE = 500_000_000L
    }
}
