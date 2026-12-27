package com.carangels.app.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class CarLimitException : Exception()

class DocumentLimitException : Exception()

class ConversationLimitException : Exception()

/** The picture to put on a stamp. */
sealed interface NewPhoto {
    data class Own(val source: Uri) : NewPhoto
    data class Found(val photo: FoundPhoto) : NewPhoto
}

class GarageRepository(
    private val dao: GarageDao,
    private val files: GarageFiles,
    private val carLimit: () -> Int,
    private val documentLimit: () -> Int,
    private val conversationLimit: () -> Int,
) {
    val maxCars get() = carLimit()

    fun observeCars(): Flow<List<CarWithCount>> = dao.observeCars()
    fun observeCar(carId: String): Flow<Car?> = dao.observeCar(carId)
    fun observeSpecs(carId: String): Flow<List<CarSpec>> = dao.observeSpecs(carId)
    fun observeDocuments(carId: String): Flow<List<CarDocument>> = dao.observeDocuments(carId)
    fun observeDocumentCount(): Flow<Int> = dao.observeDocumentCount()
    fun observeWebSites(carId: String): Flow<List<WebSite>> = dao.observeWebSites(carId)
    fun observeSiteFiles(carId: String): Flow<List<SiteFile>> = dao.observeSiteFiles(carId)
    fun observeNotes(carId: String): Flow<List<Note>> = dao.observeNotes(carId)
    fun observeConversations(carId: String): Flow<List<Conversation>> = dao.observeConversations(carId)
    fun observeConversationCount(): Flow<Int> = dao.observeConversationCount()
    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> = dao.observeMessages(conversationId)
    fun observeShownPages(conversationId: Long): Flow<List<ShownPage>> = dao.observeShownPages(conversationId)
    fun observeLinks(conversationId: Long): Flow<List<MessageLink>> = dao.observeLinks(conversationId)

    suspend fun car(carId: String): Car? = dao.car(carId)

    fun photoFile(car: Car): File? = files.photo(car)
    fun documentFile(document: CarDocument): File = files.document(document)
    fun noteFile(note: Note): File = files.note(note)

    /**
     * Saves the car with exactly these [specs]. When [newPhoto] is given it replaces the current photo.
     *
     * @throws CarLimitException when the car is new and the garage is full
     */
    suspend fun saveCar(car: Car, specs: List<CarSpec>, newPhoto: NewPhoto?) = withContext(Dispatchers.IO) {
        val updated = when (newPhoto) {
            null -> car
            is NewPhoto.Own -> car.copy(photo = files.importPhoto(car.id, newPhoto.source), photoCredit = null)
            is NewPhoto.Found ->
                car.copy(photo = files.savePhoto(car.id, newPhoto.photo.jpeg), photoCredit = newPhoto.photo.credit)
        }
        var saved = false
        try {
            saved = dao.saveCar(updated, specs, carLimit())
            if (!saved) throw CarLimitException()
        } finally {
            if (!saved && newPhoto != null) updated.photo?.let { files.deletePhoto(car.id, it) }
        }
        if (newPhoto != null) car.photo?.let { files.deletePhoto(car.id, it) }
    }

    suspend fun deleteCar(carId: String) = withContext(Dispatchers.IO) {
        dao.deleteCar(carId)
        files.deleteCar(carId)
    }

    /** @throws DocumentLimitException when the garage is full */
    suspend fun addDocument(carId: String, source: Uri) = add { files.importDocument(carId, source) }

    /**
     * Adds a file from a website, which [download] writes to the place it is given.
     *
     * @throws DocumentLimitException when the garage is full
     */
    suspend fun addFromWeb(carId: String, file: SiteFile, download: (File) -> Unit) = add { files.addFromWeb(carId, file, download) }

    suspend fun hasDocumentFrom(carId: String, url: String): Boolean = dao.hasDocumentFrom(carId, url)

    private suspend fun add(create: () -> CarDocument) = withContext(Dispatchers.IO) {
        val document = create()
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
        if (document.kind != DocumentKind.PDF) dao.readAgain(document.id)
    }

    suspend fun deleteDocument(document: CarDocument) = withContext(Dispatchers.IO) {
        dao.deleteDocument(document)
        files.document(document).delete()
    }

    /**
     * Pages of this car's documents that match the question: the best [forText] for the assistant to read, plus up to
     * [extraPictures] more that show a drawing, photo or moment of a video.
     */
    suspend fun findPages(carId: String, question: String, forText: Int = 3, extraPictures: Int = 2, excerpt: Int = 900): List<FoundPage> =
        withContext(Dispatchers.Default) {
            val search = PageSearch.forQuestion(question)
            if (search.isEmpty) return@withContext emptyList()
            // The same manual can be there twice, for example once added by hand and once from a website.
            val ranked = search.rank(dao.findPages(carId, search.matchQuery)).distinctBy { it.text }
            val best = ranked.take(forText)
            val shown = (ranked - best.toSet()).filter { it.hasPicture }.take(extraPictures)
            best.mapNotNull { page ->
                dao.document(page.documentId)?.let { FoundPage(it, page, withNextPage(it, page, search.excerpt(page.text, excerpt), excerpt, ranked)) }
            } + shown.mapNotNull { page ->
                // The owner sees these pages. The model only has to know what is on them.
                dao.document(page.documentId)?.let { FoundPage(it, page, search.excerpt(page.text, minOf(excerpt, SHORT_EXCERPT))) }
            }
        }

    /** A job often goes on over the page. When there is room left, the start of the next page follows. */
    private suspend fun withNextPage(document: CarDocument, page: DocumentPage, excerpt: String, room: Int, found: List<DocumentPage>): String {
        val left = room - excerpt.length
        if (document.kind == DocumentKind.IMAGE || left < SHORT_EXCERPT || found.any { it.documentId == page.documentId && it.number > page.number && it.number <= page.number + 1 }) return excerpt
        val next = dao.pagesAfter(page.documentId, page.number, 1).firstOrNull()?.text?.trim().orEmpty()
        return if (next.isEmpty()) excerpt else "$excerpt\n(next page:) ${PageSearch.cut(next, left - 20)}"
    }

    /** Every page that holds one of the words in [query], a full-text search of SQLite. */
    suspend fun pagesWith(carId: String, query: String): List<DocumentPage> = dao.findPages(carId, query)

    suspend fun document(documentId: String): CarDocument? = dao.document(documentId)

    fun observePictures(conversationId: Long): Flow<List<MessagePicture>> = dao.observePictures(conversationId)

    fun pictureFile(carId: String, picture: MessagePicture): File = files.picture(carId, picture.fileName)

    /** Keeps pictures from web pages with an answer. */
    suspend fun addPictures(carId: String, messageId: Long, pictures: List<WebPicture>) = withContext(Dispatchers.IO) {
        dao.insertMessagePictures(pictures.mapIndexed { index, it ->
            MessagePicture(messageId, index, it.source, it.caption, it.pageUrl, files.savePicture(carId, it.jpeg))
        })
    }

    /** The text of a page shown under an answer. */
    suspend fun textOf(shown: ShownPage): String = dao.pageText(shown.document.id, shown.page).orEmpty()

    suspend fun addWebSite(carId: String, url: String) =
        dao.addWebSite(WebSite(UUID.randomUUID().toString(), carId, url, System.currentTimeMillis()))

    suspend fun deleteWebSite(site: WebSite) = dao.deleteWebSite(site)

    /** Keeps the result of a scan, so it is still there after the app was closed. */
    suspend fun saveScan(site: WebSite, found: List<SiteFile>) = dao.saveScan(site.id, found, System.currentTimeMillis())

    /** Stores a note and the PDF that [write] creates. [write] returns the number of pages. */
    suspend fun addNote(carId: String, title: String, write: (File) -> Int): Note = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        var note = Note(id, carId, title, "$id.pdf", pageCount = 0, createdAt = System.currentTimeMillis())
        files.writeNote(note) { note = note.copy(pageCount = write(it)) }
        try {
            dao.addNote(note)
        } catch (e: Exception) { // For example when the car was deleted in the meantime.
            files.note(note).delete()
            throw e
        }
        note
    }

    suspend fun renameNote(note: Note, title: String) = dao.renameNote(note.id, title)

    suspend fun deleteNote(note: Note) = withContext(Dispatchers.IO) {
        dao.deleteNote(note)
        files.note(note).delete()
    }

    /** @throws ConversationLimitException when no more can be stored */
    suspend fun startConversation(carId: String, title: String, useWeb: Boolean): Long =
        dao.addConversation(
            Conversation(carId = carId, title = title, useWeb = useWeb, updatedAt = System.currentTimeMillis()),
            conversationLimit(),
        ) ?: throw ConversationLimitException()

    suspend fun deleteConversation(carId: String, conversationId: Long) = withContext(Dispatchers.IO) {
        val pictures = dao.observePictures(conversationId).first()
        dao.deleteConversation(conversationId)
        pictures.forEach { files.picture(carId, it.fileName).delete() }
    }

    suspend fun setUseWeb(conversationId: Long, useWeb: Boolean) = dao.setUseWeb(conversationId, useWeb)

    suspend fun addMessage(
        conversationId: Long,
        role: ChatRole,
        text: String,
        pages: List<FoundPage> = emptyList(),
        web: List<WebPage> = emptyList(),
    ): Long = dao.addMessage(
        ChatMessage(conversationId = conversationId, role = role, text = text, sentAt = System.currentTimeMillis()),
        pages,
        web,
    )

    private companion object {
        const val SHORT_EXCERPT = 320
    }
}
