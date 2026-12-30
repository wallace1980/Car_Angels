package com.carangels.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.carangels.app.R
import com.carangels.app.UserException
import java.io.File
import java.util.UUID

/**
 * Files on disk, one folder per car:
 *
 *     files/garage/<carId>/<photo>
 *     files/garage/<carId>/documents/<file>
 *     files/garage/<carId>/notes/<file>
 *     files/garage/<carId>/web/<file>
 *     files/garage/<carId>/bills/<file>
 */
class GarageFiles(private val context: Context) {
    private val root = File(context.filesDir, "garage")

    private fun carFolder(carId: String) = File(root, carId)

    fun photo(car: Car): File? = car.photo?.let { File(carFolder(car.id), it) }

    fun document(document: CarDocument): File = File(carFolder(document.carId), "documents/${document.fileName}")

    fun note(note: Note): File = File(carFolder(note.carId), "notes/${note.fileName}")

    fun picture(carId: String, fileName: String): File = File(carFolder(carId), "web/$fileName")

    /** Keeps a picture from a web page. */
    fun savePicture(carId: String, jpeg: ByteArray): String {
        val name = "${UUID.randomUUID()}.jpg"
        picture(carId, name).apply { parentFile?.mkdirs() }.writeBytes(jpeg)
        return name
    }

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
            else -> throw UserException("Not a PDF, picture or video", R.string.problem_kind, title)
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

    fun bill(carId: String, file: BillFile): File = File(carFolder(carId), "bills/${file.fileName}")

    /** Copies a page or file of a bill in. A bill is a PDF or a picture. */
    fun importBill(carId: String, source: Uri): BillFile {
        val mimeType = context.contentResolver.getType(source) ?: "image/jpeg" // Pages of the scanner come as plain files.
        val kind = when {
            mimeType == "application/pdf" -> DocumentKind.PDF
            mimeType.startsWith("image/") -> DocumentKind.IMAGE
            else -> throw UserException("Not a PDF or picture", R.string.problem_bill_kind, displayName(source))
        }
        val id = UUID.randomUUID().toString()
        val file = BillFile(id = id, fileName = "$id.${MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"}", mimeType = mimeType, kind = kind, pageCount = 1)
        copy(source, bill(carId, file))
        return file
    }

    /** The place for a photo that the camera app takes. [delete] clears it for the next one. */
    fun billPhoto(delete: Boolean): File = File(context.cacheDir, "shared/bill.jpg").apply { parentFile?.mkdirs(); if (delete) delete() }

    /** Deletes files of bills that no entry has any more, such as those of a form that was never saved. */
    fun keepBills(carId: String, names: Set<String>) {
        File(carFolder(carId), "bills").listFiles().orEmpty().filter { it.name !in names }.forEach { it.delete() }
    }

    /** Adds a file from a website. [write] fills the file it is given. */
    fun addFromWeb(carId: String, file: SiteFile, write: (File) -> Unit): CarDocument {
        val id = UUID.randomUUID().toString()
        val extension = file.url.substringBefore('?').substringBefore('#').substringAfterLast('/')
            .substringAfterLast('.', "").lowercase().ifEmpty { "pdf" }
        val document = CarDocument(
            id = id,
            carId = carId,
            title = file.title,
            kind = file.kind,
            mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: when (file.kind) {
                DocumentKind.PDF -> "application/pdf"
                DocumentKind.IMAGE -> "image/*"
                DocumentKind.VIDEO -> "video/*"
            },
            fileName = "$id.$extension",
            sizeBytes = 0,
            addedAt = System.currentTimeMillis(),
            sourceUrl = file.url,
        )
        val target = document(document)
        writeOrDelete(target, write)
        return document.copy(sizeBytes = target.length())
    }

    /** Creates the file of a note, or leaves nothing behind when [write] fails. */
    fun writeNote(note: Note, write: (File) -> Unit) = writeOrDelete(note(note), write)

    private fun writeOrDelete(target: File, write: (File) -> Unit) {
        target.parentFile?.mkdirs()
        try {
            write(target)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun deleteCar(carId: String) {
        carFolder(carId).deleteRecursively()
    }

    private fun displayName(source: Uri): String =
        context.contentResolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: source.lastPathSegment
            ?: "Document"

    private fun copy(source: Uri, target: File) = writeOrDelete(target) {
        val input = context.contentResolver.openInputStream(source) ?: throw unreadable()
        input.use { from -> it.outputStream().use { to -> from.copyTo(to) } }
    }

    private fun unreadable() = UserException("The file cannot be read", R.string.problem_unreadable)
}
