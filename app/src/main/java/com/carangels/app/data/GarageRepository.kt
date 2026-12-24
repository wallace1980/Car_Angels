package com.carangels.app.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class DocumentLimitException : Exception()

/** The picture to put on a stamp. */
sealed interface NewPhoto {
    data class Own(val source: Uri) : NewPhoto
    data class Found(val photo: FoundPhoto) : NewPhoto
}

class GarageRepository(
    private val dao: GarageDao,
    private val files: GarageFiles,
    private val documentLimit: () -> Int,
) {
    fun observeCars(): Flow<List<CarWithCount>> = dao.observeCars()
    fun observeCar(carId: String): Flow<Car?> = dao.observeCar(carId)
    fun observeSpecs(carId: String): Flow<List<CarSpec>> = dao.observeSpecs(carId)
    fun observeDocuments(carId: String): Flow<List<CarDocument>> = dao.observeDocuments(carId)
    fun observeDocumentCount(): Flow<Int> = dao.observeDocumentCount()
    fun observeMessages(carId: String): Flow<List<ChatMessage>> = dao.observeMessages(carId)
    fun observeShownPages(carId: String): Flow<List<ShownPage>> = dao.observeShownPages(carId)

    suspend fun car(carId: String): Car? = dao.car(carId)

    fun photoFile(car: Car): File? = files.photo(car)
    fun documentFile(document: CarDocument): File = files.document(document)

    /** Saves the car with exactly these [specs]. When [newPhoto] is given it replaces the current photo. */
    suspend fun saveCar(car: Car, specs: List<CarSpec>, newPhoto: NewPhoto?) = withContext(Dispatchers.IO) {
        val updated = when (newPhoto) {
            null -> car
            is NewPhoto.Own -> car.copy(photo = files.importPhoto(car.id, newPhoto.source), photoCredit = null)
            is NewPhoto.Found ->
                car.copy(photo = files.savePhoto(car.id, newPhoto.photo.jpeg), photoCredit = newPhoto.photo.credit)
        }
        dao.saveCar(updated, specs)
        if (newPhoto != null) car.photo?.let { files.deletePhoto(car.id, it) }
    }

    suspend fun deleteCar(carId: String) = withContext(Dispatchers.IO) {
        dao.deleteCar(carId)
        files.deleteCar(carId)
    }

    /** @throws DocumentLimitException when the garage is full */
    suspend fun addDocument(carId: String, source: Uri) = withContext(Dispatchers.IO) {
        val document = files.importDocument(carId, source)
        var added = false
        try {
            added = dao.addDocument(document, documentLimit())
            if (!added) throw DocumentLimitException()
        } finally {
            if (!added) files.document(document).delete()
        }
    }

    suspend fun renameDocument(document: CarDocument, title: String) {
        dao.renameDocument(document.id, title)
        // A photo or video is found by its title, so read it again under the new one.
        if (document.kind != DocumentKind.PDF) dao.setReadState(document.id, ReadState.WAITING)
    }

    suspend fun deleteDocument(document: CarDocument) = withContext(Dispatchers.IO) {
        dao.deleteDocument(document)
        files.document(document).delete()
    }

    /**
     * Pages of this car's documents that match the question: the best [forText] for the assistant to read, plus up to
     * [extraPictures] more that show a drawing or photo.
     */
    suspend fun findPages(carId: String, question: String, forText: Int = 3, extraPictures: Int = 2): List<FoundPage> =
        withContext(Dispatchers.Default) {
            val search = PageSearch.forQuestion(question)
            if (search.isEmpty) return@withContext emptyList()
            val ranked = search.rank(dao.findPages(carId, search.matchQuery))
            val best = ranked.take(forText)
            (best + (ranked - best.toSet()).filter { it.hasPicture }.take(extraPictures)).mapNotNull { page ->
                dao.document(page.documentId)?.let { FoundPage(it, page, search.excerpt(page.text)) }
            }
        }

    suspend fun addMessage(carId: String, role: ChatRole, text: String, pages: List<FoundPage> = emptyList()) =
        dao.addMessage(ChatMessage(carId = carId, role = role, text = text, sentAt = System.currentTimeMillis()), pages)
}
