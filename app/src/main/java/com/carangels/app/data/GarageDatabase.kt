package com.carangels.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [
        Car::class, CarSpec::class, CarDocument::class, DocumentPage::class, PageIndex::class,
        ChatMessage::class, MessagePage::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class GarageDatabase : RoomDatabase() {
    abstract fun dao(): GarageDao

    companion object {
        fun open(context: Context): GarageDatabase =
            Room.databaseBuilder(context, GarageDatabase::class.java, "garage.db").build()
    }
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

    @Transaction
    open suspend fun saveCar(car: Car, specs: List<CarSpec>) {
        upsertCar(car)
        deleteSpecs(car.id)
        addSpecs(specs)
    }

    @Query("SELECT * FROM documents WHERE carId = :carId ORDER BY addedAt DESC")
    abstract fun observeDocuments(carId: String): Flow<List<CarDocument>>

    @Query("SELECT COUNT(*) FROM documents")
    abstract fun observeDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents")
    protected abstract suspend fun documentCount(): Int

    @Insert
    protected abstract suspend fun insertDocument(document: CarDocument)

    /** Returns false, and adds nothing, when the garage already holds [limit] documents. */
    @Transaction
    open suspend fun addDocument(document: CarDocument, limit: Int): Boolean {
        if (documentCount() >= limit) return false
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

    @Query("UPDATE documents SET pageCount = :pageCount, pagesRead = :pagesRead WHERE id = :documentId")
    abstract suspend fun setProgress(documentId: String, pageCount: Int, pagesRead: Int)

    @Query("UPDATE documents SET readState = :state WHERE id = :documentId")
    abstract suspend fun setReadState(documentId: String, state: ReadState)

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

    @Query(
        "SELECT pages.* FROM pages JOIN page_index ON pages.id = page_index.rowid " +
            "WHERE page_index MATCH :match AND pages.carId = :carId LIMIT 3000",
    )
    abstract suspend fun findPages(carId: String, match: String): List<DocumentPage>

    // Conversation

    @Query("SELECT * FROM messages WHERE carId = :carId ORDER BY id")
    abstract fun observeMessages(carId: String): Flow<List<ChatMessage>>

    @Query(
        "SELECT message_pages.messageId, message_pages.position, message_pages.page, documents.* FROM message_pages " +
            "JOIN documents ON documents.id = message_pages.documentId WHERE documents.carId = :carId " +
            "ORDER BY message_pages.position",
    )
    abstract fun observeShownPages(carId: String): Flow<List<ShownPage>>

    @Insert
    protected abstract suspend fun insertMessage(message: ChatMessage): Long

    @Insert
    protected abstract suspend fun insertMessagePages(pages: List<MessagePage>)

    @Transaction
    open suspend fun addMessage(message: ChatMessage, pages: List<FoundPage>) {
        val id = insertMessage(message)
        insertMessagePages(pages.mapIndexed { index, it -> MessagePage(id, index + 1, it.document.id, it.page.number) })
    }
}
