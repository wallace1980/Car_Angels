package com.carangels.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What the assistant has learned. A phone cannot change the weights of a model, so all of this is kept beside it: what
 * each model found out about the documents and jobs, and what the owner told the assistant.
 *
 * `model` is the file name of the model that learned it. Nothing learned from one car's documents or owner reaches
 * another car.
 */
enum class LessonKind {
    /** A rule of the trade from a web page, without values. The model wrote it, and the page says it. */
    WEB,

    /** A sentence of the owner about the car, word for word. */
    OWNER,
}

@Entity(
    tableName = "lessons",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId"), Index("model")],
)
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: LessonKind,
    /** Null for what the owner said, which counts for every model. */
    val model: String?,
    /** Null for a rule that fits any car. */
    val carId: String?,
    /** The job or subject, see [com.carangels.app.learn.Curriculum]. Empty when there is none. */
    val topic: String,
    /** The web page, or empty. */
    val title: String,
    val url: String?,
    val text: String,
    val learnedAt: Long,
)

/** What one model says a document is about. Empty when it could not tell. */
@Entity(
    tableName = "document_cards",
    primaryKeys = ["documentId", "model"],
    foreignKeys = [ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class DocumentCard(
    val documentId: String,
    val model: String,
    val carId: String,
    val text: String,
    val writtenAt: Long,
)

/** Whether a page really describes a job, as one model judged in a training. */
@Entity(
    tableName = "page_advice",
    primaryKeys = ["model", "topic", "documentId", "page"],
    foreignKeys = [ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("documentId"), Index("carId")],
)
data class PageAdvice(
    val model: String,
    val topic: String,
    val documentId: String,
    val page: Int,
    val carId: String,
    val fits: Boolean,
)

/** A question the owner asked. It stays when the conversation is deleted, until the owner removes it. */
@Entity(
    tableName = "asked",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class Asked(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val text: String,
    val topic: String,
    /** Whether the car's documents had a page about it. Without one, the next training looks for it first. */
    val answered: Boolean,
    val askedAt: Long,
)

/** A page that helped with a question: the answer cited it, or the owner opened it. */
@Entity(
    tableName = "useful_pages",
    primaryKeys = ["askedId", "documentId", "page"],
    foreignKeys = [
        ForeignKey(Asked::class, ["id"], ["askedId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("documentId")],
)
data class UsefulPage(val askedId: Long, val documentId: String, val page: Int, val times: Int)

/** How often a model went through a subject. The next training goes on with those it knows least. */
@Entity(tableName = "trained_topics", primaryKeys = ["model", "topic"])
data class TrainedTopic(val model: String, val topic: String, val rounds: Int, val lastAt: Long)

/** One training of a model. */
@Entity(tableName = "trainings", indices = [Index("model")])
data class Training(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val model: String,
    val finishedAt: Long,
    val topics: Int,
    val pages: Int,
    val webPages: Int,
    val rules: Int,
)
