package com.carangels.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** All trainings of one model together. */
data class TrainingTotal(val times: Int, val topics: Int, val pages: Int, val webPages: Int, val rules: Int)

@Dao
abstract class LearnDao {
    // Documents

    @Upsert
    abstract suspend fun saveCard(card: DocumentCard)

    @Query("SELECT * FROM document_cards WHERE carId = :carId AND model = :model AND text != ''")
    abstract suspend fun cards(carId: String, model: String): List<DocumentCard>

    @Query("SELECT COUNT(*) FROM document_cards WHERE carId = :carId AND model = :model")
    abstract fun observeCardCount(carId: String, model: String): Flow<Int>

    @Query("DELETE FROM document_cards WHERE carId = :carId AND model = :model")
    abstract suspend fun deleteCards(carId: String, model: String)

    /** Short documents first, so the bar moves soon. */
    @Query(
        "SELECT documents.* FROM documents LEFT JOIN document_cards ON document_cards.documentId = documents.id AND document_cards.model = :model " +
            "WHERE documents.carId IN (:carIds) AND documents.readState = 'READY' AND document_cards.documentId IS NULL ORDER BY documents.pageCount, documents.addedAt LIMIT 1",
    )
    abstract fun observeNextWithoutCard(carIds: List<String>, model: String): Flow<CarDocument?>

    // Trainings

    @Upsert
    abstract suspend fun saveAdvice(advice: List<PageAdvice>)

    @Query("SELECT * FROM page_advice WHERE carId = :carId AND model = :model AND topic = :topic")
    abstract suspend fun advice(carId: String, model: String, topic: String): List<PageAdvice>

    @Query("SELECT * FROM trained_topics WHERE model = :model")
    abstract suspend fun topics(model: String): List<TrainedTopic>

    @Upsert
    abstract suspend fun saveTopic(topic: TrainedTopic)

    @Insert
    abstract suspend fun addTraining(training: Training)

    @Query(
        "SELECT COUNT(*) AS times, COALESCE(SUM(topics), 0) AS topics, COALESCE(SUM(pages), 0) AS pages, COALESCE(SUM(webPages), 0) AS webPages, " +
            "COALESCE(SUM(rules), 0) AS rules FROM trainings WHERE model = :model",
    )
    abstract fun observeTotal(model: String): Flow<TrainingTotal>

    // Lessons

    @Insert
    abstract suspend fun addLessons(lessons: List<Lesson>)

    @Query("SELECT * FROM lessons WHERE kind = :kind AND (model IS NULL OR model = :model) AND (carId IS NULL OR carId = :carId) ORDER BY learnedAt DESC, id DESC")
    abstract suspend fun lessons(kind: LessonKind, carId: String, model: String): List<Lesson>

    @Query("SELECT * FROM lessons WHERE model IS NULL OR model = :model ORDER BY learnedAt DESC, id DESC")
    abstract fun observeLessons(model: String): Flow<List<Lesson>>

    @Query("SELECT EXISTS(SELECT 1 FROM lessons WHERE model = :model AND url = :url AND topic = :topic)")
    abstract suspend fun knowsPage(model: String, url: String, topic: String): Boolean

    @Query("DELETE FROM lessons WHERE id = :id")
    abstract suspend fun deleteLesson(id: Long)

    // Questions

    @Insert
    protected abstract suspend fun insertAsked(asked: Asked): Long

    @Query("DELETE FROM asked WHERE carId = :carId AND id NOT IN (SELECT id FROM asked WHERE carId = :carId ORDER BY id DESC LIMIT :keep)")
    protected abstract suspend fun forgetOldest(carId: String, keep: Int)

    @Transaction
    open suspend fun addAsked(asked: Asked, keep: Int): Long = insertAsked(asked).also { forgetOldest(asked.carId, keep) }

    @Query("SELECT * FROM asked WHERE carId = :carId ORDER BY id DESC")
    abstract suspend fun asked(carId: String): List<Asked>

    @Query("SELECT * FROM asked ORDER BY id DESC LIMIT :count")
    abstract suspend fun lastAsked(count: Int): List<Asked>

    @Query("SELECT COUNT(*) FROM asked")
    abstract fun observeAskedCount(): Flow<Int>

    @Query("SELECT * FROM useful_pages WHERE askedId IN (:ids)")
    abstract suspend fun usefulPages(ids: List<Long>): List<UsefulPage>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertUseful(page: UsefulPage): Long

    @Query("UPDATE useful_pages SET times = times + 1 WHERE askedId = :askedId AND documentId = :documentId AND page = :page")
    protected abstract suspend fun countUseful(askedId: Long, documentId: String, page: Int)

    @Transaction
    open suspend fun addUseful(askedId: Long, documentId: String, page: Int) {
        if (insertUseful(UsefulPage(askedId, documentId, page, times = 1)) == -1L) countUseful(askedId, documentId, page)
    }

    // Forgetting

    @Query("DELETE FROM lessons") protected abstract suspend fun deleteLessons()
    @Query("DELETE FROM asked") protected abstract suspend fun deleteAsked()
    @Query("DELETE FROM page_advice") protected abstract suspend fun deleteAdvice()
    @Query("DELETE FROM trained_topics") protected abstract suspend fun deleteTopics()
    @Query("DELETE FROM trainings") protected abstract suspend fun deleteTrainings()

    /** Everything but what the models know about the documents, which [deleteCards] and a refresh renew. */
    @Transaction
    open suspend fun forgetAll() {
        deleteLessons()
        deleteAsked()
        deleteAdvice()
        deleteTopics()
        deleteTrainings()
    }
}
