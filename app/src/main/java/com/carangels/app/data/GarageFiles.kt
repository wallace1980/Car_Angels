package com.carangels.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Files on disk, one folder per car:
 *
 *     files/garage/<carId>/<photo>
 *     files/garage/<carId>/documents/<file>
 */
class GarageFiles(private val context: Context) {
    private val root = File(context.filesDir, "garage")

    private fun carFolder(carId: String) = File(root, carId)

    fun photo(car: Car): File? = car.photo?.let { File(carFolder(car.id), it) }

    fun document(document: CarDocument): File = File(carFolder(document.carId), "documents/${document.fileName}")

    /** Copies a photo in under a new name, so image caches never show the previous one. */
    fun importPhoto(carId: String, source: Uri): String {
        val name = "photo-${UUID.randomUUID()}"
        copy(source, File(carFolder(carId), name))
        return name
    }

    fun savePhoto(carId: String, jpeg: ByteArray): String {
        val name = "photo-${UUID.randomUUID()}"
        File(carFolder(carId).apply { mkdirs() }, name).writeBytes(jpeg)
        return name
    }

    fun deletePhoto(carId: String, name: String) {
        File(carFolder(carId), name).delete()
    }

    fun importDocument(carId: String, source: Uri): CarDocument {
        val title = displayName(source)
        val mimeType = context.contentResolver.getType(source).orEmpty()
        val kind = when {
            mimeType == "application/pdf" -> DocumentKind.PDF
            mimeType.startsWith("image/") -> DocumentKind.IMAGE
            mimeType.startsWith("video/") -> DocumentKind.VIDEO
            else -> throw IOException("$title is not a PDF, picture or video")
        }
        val id = UUID.randomUUID().toString()
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        val document = CarDocument(
            id = id,
            carId = carId,
            title = title,
            kind = kind,
            mimeType = mimeType,
            fileName = if (extension == null) id else "$id.$extension",
            sizeBytes = 0,
            addedAt = System.currentTimeMillis(),
        )
        val target = document(document)
        copy(source, target)
        return document.copy(sizeBytes = target.length())
    }

    fun addPdf(carId: String, title: String, sourceUrl: String, write: (File) -> Unit): CarDocument {
        val id = UUID.randomUUID().toString()
        val document = CarDocument(
            id = id,
            carId = carId,
            title = title,
            kind = DocumentKind.PDF,
            mimeType = "application/pdf",
            fileName = "$id.pdf",
            sizeBytes = 0,
            addedAt = System.currentTimeMillis(),
            sourceUrl = sourceUrl,
        )
        val target = document(document)
        target.parentFile?.mkdirs()
        try {
            write(target)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return document.copy(sizeBytes = target.length())
    }

    fun deleteCar(carId: String) {
        carFolder(carId).deleteRecursively()
    }

    private fun displayName(source: Uri): String =
        context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: source.lastPathSegment
            ?: "Document"

    private fun copy(source: Uri, target: File) {
        target.parentFile?.mkdirs()
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("The file cannot be read")
            input.use { from -> target.outputStream().use { to -> from.copyTo(to) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }
}
