package com.carangels.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Database(
    entities = [
        Car::class, CarSpec::class, CarDocument::class, DocumentPage::class, PageIndex::class,
        Conversation::class, ChatMessage::class, MessagePage::class, MessageLink::class, WebSite::class,
        ServiceItem::class, ServiceRecord::class, OdometerReading::class, Inspection::class, InspectionFault::class,
        SiteFile::class, Note::class, MessagePicture::class,
        OutService::class, OutServiceItem::class, BillFile::class, StatePoint::class, StateReport::class,
        Lesson::class, DocumentCard::class, PageAdvice::class, Asked::class, UsefulPage::class, TrainedTopic::class, Training::class,
    ],
    version = 8,
    // Room writes these itself because they only add tables or columns. 2 to 3 changes data, so it is written by hand.
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
    ],
)
@TypeConverters(Dates::class)
abstract class GarageDatabase : RoomDatabase() {
    abstract fun dao(): GarageDao
    abstract fun service(): ServiceDao
    abstract fun state(): StateDao
    abstract fun learn(): LearnDao

    companion object {
        fun open(context: Context): GarageDatabase =
            Room.databaseBuilder(context, GarageDatabase::class.java, "garage.db").addMigrations(Migration2To3).build()
    }
}

class Dates {
    @TypeConverter fun toDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
    @TypeConverter fun toDay(date: LocalDate?): Long? = date?.toEpochDay()
}

/** A page picture together with the document it comes from. */
data class ShownPage(
    val messageId: Long,
    val position: Int,
    val page: Int,
    @Embedded val document: CarDocument,
)

/** Every query for a car's material takes a car id, so one car's documents cannot leak into another's. */
@Dao
abstract class GarageDao {
    @Query(
        "SELECT cars.*, (SELECT COUNT(*) FROM documents WHERE documents.carId = cars.id) AS documentCount " +
            "FROM cars ORDER BY createdAt",
    )
    abstract fun observeCars(): Flow<List<CarWithCount>>

    @Query("SELECT * FROM cars WHERE id = :carId")
    abstract fun observeCar(carId: String): Flow<Car?>

    @Query("SELECT * FROM cars WHERE id = :carId")
    abstract suspend fun car(carId: String): Car?

    @Upsert
    protected abstract suspend fun upsertCar(car: Car)

    @Query("DELETE FROM cars WHERE id = :carId")
    abstract suspend fun deleteCar(carId: String)

    @Query("SELECT * FROM specs WHERE carId = :carId")
    abstract fun observeSpecs(carId: String): Flow<List<CarSpec>>

    @Query("DELETE FROM specs WHERE carId = :carId")
    protected abstract suspend fun deleteSpecs(carId: String)

    @Insert
    protected abstract suspend fun addSpecs(specs: List<CarSpec>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertReading(reading: OdometerReading)

    @Query("SELECT COUNT(*) FROM cars")
    protected abstract suspend fun carCount(): Int

    /**
     * Notes the odometer in the car's history when it changed.
     *
     * @return false, with nothing saved, when the car is new and the garage already holds [limit] cars
     */
    @Transaction
    open suspend fun saveCar(car: Car, specs: List<CarSpec>, limit: Int = UNLIMITED, today: LocalDate = LocalDate.now()): Boolean {
        val old = car(car.id)
        if (old == null && carCount() >= limit) return false
        val before = old?.odometerKm
        upsertCar(car)
        if (car.odometerKm != null && car.odometerKm != before) insertReading(OdometerReading(car.id, today, car.odometerKm))
        deleteSpecs(car.id)
        addSpecs(specs)
        return true
    }

    @Query("SELECT * FROM documents WHERE carId = :carId ORDER BY addedAt DESC")
    abstract fun observeDocuments(carId: String): Flow<List<CarDocument>>

    @Query("SELECT COUNT(*) FROM documents WHERE carId = :carId")
    protected abstract suspend fun documentCount(carId: String): Int

    @Insert
    protected abstract suspend fun insertDocument(document: CarDocument)

    /** Returns false, and adds nothing, when the car already has [limit] documents. */
    @Transaction
    open suspend fun addDocument(document: CarDocument, limit: Int): Boolean {
        if (documentCount(document.carId) >= limit) return false
        insertDocument(document)
        return true
    }

    @Delete
    abstract suspend fun deleteDocument(document: CarDocument)

    @Query("UPDATE documents SET title = :title WHERE id = :documentId")
    abstract suspend fun renameDocument(documentId: String, title: String)

    // Reading documents

    @Query("SELECT * FROM documents WHERE readState = 'WAITING' ORDER BY addedAt LIMIT 1")
    abstract fun observeNextToRead(): Flow<CarDocument?>

    @Query("SELECT * FROM documents WHERE id = :documentId")
    abstract suspend fun document(documentId: String): CarDocument?

    @Query("SELECT EXISTS(SELECT 1 FROM documents WHERE carId = :carId AND sourceUrl = :url)")
    abstract suspend fun hasDocumentFrom(carId: String, url: String): Boolean

    @Query("UPDATE documents SET pageCount = :pageCount, pagesRead = :pagesRead WHERE id = :documentId")
    abstract suspend fun setProgress(documentId: String, pageCount: Int, pagesRead: Int)

    @Query("UPDATE documents SET readState = 'WAITING', pagesRead = 0, studied = 0 WHERE id = :documentId")
    abstract suspend fun readAgain(documentId: String)

    /** Reads documents again that a version before [version] has read. */
    @Query("UPDATE documents SET readState = 'WAITING', pagesRead = 0, studied = 0 WHERE readState = 'READY' AND readBy < :version")
    abstract suspend fun readAgain(version: Int)

    /** Tries the documents of a car again that could not be read. */
    @Query("UPDATE documents SET readState = 'WAITING', pagesRead = 0 WHERE carId = :carId AND readState = 'FAILED'")
    abstract suspend fun readFailedAgain(carId: String)

    @Query("UPDATE documents SET readState = :state, readBy = :version WHERE id = :documentId")
    abstract suspend fun finishReading(documentId: String, state: ReadState, version: Int)

    // Photos first: they take a moment, and a video can take minutes.
    @Query("SELECT * FROM documents WHERE readState = 'READY' AND studied = 0 AND kind IN ('IMAGE', 'VIDEO') ORDER BY kind, addedAt LIMIT 1")
    abstract fun observeNextToStudy(): Flow<CarDocument?>

    @Query("UPDATE documents SET studied = 1 WHERE id = :documentId")
    abstract suspend fun setStudied(documentId: String)

    @Query("SELECT * FROM pages WHERE documentId = :documentId ORDER BY number")
    abstract suspend fun pagesOf(documentId: String): List<DocumentPage>

    @Query("SELECT * FROM pages WHERE documentId = :documentId AND number > :number ORDER BY number LIMIT :count")
    abstract suspend fun pagesAfter(documentId: String, number: Int, count: Int): List<DocumentPage>

    @Query("DELETE FROM pages WHERE documentId = :documentId AND number NOT IN (:numbers)")
    abstract suspend fun keepPages(documentId: String, numbers: List<Int>)

    @Query("DELETE FROM pages WHERE documentId = :documentId AND number = :number")
    protected abstract suspend fun deletePage(documentId: String, number: Int)

    @Insert
    protected abstract suspend fun insertPage(page: DocumentPage)

    /** Adds the page, or replaces it. Deleting first keeps the search index in step, which REPLACE would not. */
    @Transaction
    open suspend fun addPage(page: DocumentPage) {
        deletePage(page.documentId, page.number)
        insertPage(page)
    }

    /** Only the numbers of the pages, so a car with hundreds of manuals can be searched without loading them all. */
    @Query("SELECT pages.id FROM pages JOIN page_index ON pages.id = page_index.rowid WHERE page_index MATCH :match AND pages.carId = :carId")
    abstract suspend fun findPageIds(carId: String, match: String): List<Long>

    @Query("SELECT * FROM pages WHERE id IN (:ids)")
    abstract suspend fun pages(ids: List<Long>): List<DocumentPage>

    // Websites

    @Query("SELECT * FROM websites WHERE carId = :carId ORDER BY addedAt DESC")
    abstract fun observeWebSites(carId: String): Flow<List<WebSite>>

    /** Does nothing when this car already has the address. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addWebSite(site: WebSite)

    @Delete
    abstract suspend fun deleteWebSite(site: WebSite)

    @Query("UPDATE websites SET scannedAt = :at, documentsFound = :found WHERE id = :siteId")
    protected abstract suspend fun setScanned(siteId: String, at: Long, found: Int)

    @Query("SELECT site_files.* FROM site_files JOIN websites ON websites.id = site_files.siteId WHERE websites.carId = :carId ORDER BY position")
    abstract fun observeSiteFiles(carId: String): Flow<List<SiteFile>>

    @Query("DELETE FROM site_files WHERE siteId = :siteId")
    protected abstract suspend fun deleteSiteFiles(siteId: String)

    @Insert
    protected abstract suspend fun insertSiteFiles(files: List<SiteFile>)

    /** Replaces the list of an earlier scan. */
    @Transaction
    open suspend fun saveScan(siteId: String, files: List<SiteFile>, at: Long) {
        deleteSiteFiles(siteId)
        insertSiteFiles(files)
        setScanned(siteId, at, files.size)
    }

    // Generated notes

    @Query("SELECT * FROM notes WHERE carId = :carId ORDER BY createdAt DESC")
    abstract fun observeNotes(carId: String): Flow<List<Note>>

    @Insert
    abstract suspend fun addNote(note: Note)

    @Query("UPDATE notes SET title = :title WHERE id = :noteId")
    abstract suspend fun renameNote(noteId: String, title: String)

    @Delete
    abstract suspend fun deleteNote(note: Note)

    // Conversations

    @Query("SELECT * FROM conversations WHERE carId = :carId ORDER BY updatedAt DESC")
    abstract fun observeConversations(carId: String): Flow<List<Conversation>>

    @Query("SELECT COUNT(*) FROM conversations")
    abstract fun observeConversationCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM conversations")
    protected abstract suspend fun conversationCount(): Int

    @Insert
    protected abstract suspend fun insertConversation(conversation: Conversation): Long

    /** Returns the new id, or null when [limit] conversations are already stored. */
    @Transaction
    open suspend fun addConversation(conversation: Conversation, limit: Int): Long? =
        if (conversationCount() >= limit) null else insertConversation(conversation)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    abstract suspend fun deleteConversation(conversationId: Long)

    @Query("UPDATE conversations SET useWeb = :useWeb WHERE id = :conversationId")
    abstract suspend fun setUseWeb(conversationId: Long, useWeb: Boolean)

    @Query("UPDATE conversations SET updatedAt = :at WHERE id = :conversationId")
    protected abstract suspend fun touchConversation(conversationId: Long, at: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY id")
    abstract fun observeMessages(conversationId: Long): Flow<List<ChatMessage>>

    @Query(
        "SELECT message_pages.messageId, message_pages.position, message_pages.page, documents.* FROM message_pages " +
            "JOIN documents ON documents.id = message_pages.documentId " +
            "JOIN messages ON messages.id = message_pages.messageId WHERE messages.conversationId = :conversationId " +
            "ORDER BY message_pages.position",
    )
    abstract fun observeShownPages(conversationId: Long): Flow<List<ShownPage>>

    @Query("SELECT text FROM pages WHERE documentId = :documentId AND number = :number LIMIT 1")
    abstract suspend fun pageText(documentId: String, number: Int): String?

    @Query(
        "SELECT message_links.* FROM message_links JOIN messages ON messages.id = message_links.messageId " +
            "WHERE messages.conversationId = :conversationId ORDER BY message_links.position",
    )
    abstract fun observeLinks(conversationId: Long): Flow<List<MessageLink>>

    @Insert
    protected abstract suspend fun insertMessage(message: ChatMessage): Long

    @Insert
    protected abstract suspend fun insertMessagePages(pages: List<MessagePage>)

    @Query(
        "SELECT message_pictures.* FROM message_pictures JOIN messages ON messages.id = message_pictures.messageId " +
            "WHERE messages.conversationId = :conversationId ORDER BY message_pictures.position",
    )
    abstract fun observePictures(conversationId: Long): Flow<List<MessagePicture>>

    @Insert
    abstract suspend fun insertMessagePictures(pictures: List<MessagePicture>)

    @Insert
    protected abstract suspend fun insertMessageLinks(links: List<MessageLink>)

    @Transaction
    open suspend fun addMessage(message: ChatMessage, pages: List<FoundPage>, web: List<WebPage>): Long {
        val id = insertMessage(message)
        insertMessagePages(pages.mapIndexed { index, it -> MessagePage(id, index + 1, it.document.id, it.page.number) })
        insertMessageLinks(web.mapIndexed { index, it -> MessageLink(id, pages.size + index + 1, it.title, it.url) })
        touchConversation(message.conversationId, message.sentAt)
        return id
    }
}
