package com.carangels.app.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** The .litertlm files on this phone. Models are shared by all cars because each one can weigh gigabytes. */
class ModelStore(private val context: Context) {
    private val folder = File(context.filesDir, "models")
    private val _models = MutableStateFlow(list())
    val models: StateFlow<List<File>> = _models.asStateFlow()

    fun refresh() {
        _models.value = list()
    }

    suspend fun import(source: Uri, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val (name, size) = resolver.query(source, null, null, null, null)?.use {
            it.moveToFirst()
            it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) to
                it.getLong(it.getColumnIndexOrThrow(OpenableColumns.SIZE))
        } ?: throw IOException("the file cannot be read")
        if (!name.endsWith(EXTENSION)) throw IOException("$name is not a $EXTENSION file")
        folder.mkdirs()
        if (size > folder.usableSpace) throw IOException("not enough free storage")

        // Copied under a temporary name so an interrupted import never looks like a usable model.
        val partial = File(folder, "import.partial")
        try {
            val input = resolver.openInputStream(source) ?: throw IOException("the file cannot be read")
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
            if (!partial.renameTo(File(folder, File(name).name))) throw IOException("the file cannot be saved")
        } finally {
            partial.delete()
        }
        refresh()
    }

    suspend fun delete(model: File) = withContext(Dispatchers.IO) {
        model.delete()
        refresh()
    }

    private fun list(): List<File> =
        folder.listFiles { file -> file.name.endsWith(EXTENSION) }.orEmpty().sortedBy { it.name }

    private companion object {
        const val EXTENSION = ".litertlm"
    }
}
