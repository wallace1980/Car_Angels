package com.carangels.app.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "cars")
data class Car(
    @PrimaryKey val id: String,
    val name: String,
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    val engine: String = "",
    val mileage: String = "",
    val chassisNumber: String = "",
    val description: String = "",
    /** File name inside this car's folder, or null when there is no photo. */
    val photo: String? = null,
    /** Author and licence when the photo came from Wikimedia Commons. Null for the owner's own photo. */
    val photoCredit: String? = null,
    val createdAt: Long,
) {
    /** For example "1967 Jaguar E-Type". Empty when none of the three is known. */
    val identity: String
        get() = listOfNotNull(year?.toString(), make, model).filter { it.isNotBlank() }.joinToString(" ")
}

data class CarWithCount(
    @Embedded val car: Car,
    val documentCount: Int,
)

/** One technical detail of a car. Only details the owner filled in are stored. */
@Entity(
    tableName = "specs",
    primaryKeys = ["carId", "field"],
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
)
data class CarSpec(
    val carId: String,
    val field: SpecField,
    val value: String,
)

enum class DocumentKind { PDF, IMAGE, VIDEO }

enum class ReadState { WAITING, READY, FAILED }

@Entity(
    tableName = "documents",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class CarDocument(
    @PrimaryKey val id: String,
    val carId: String,
    val title: String,
    val kind: DocumentKind,
    val mimeType: String,
    /** File name inside this car's documents folder. */
    val fileName: String,
    val sizeBytes: Long,
    val addedAt: Long,
    @ColumnInfo(defaultValue = "WAITING") val readState: ReadState = ReadState.WAITING,
    @ColumnInfo(defaultValue = "0") val pageCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val pagesRead: Int = 0,
)

/** The text found on one page of a document. Photos and videos count as a single page. */
@Entity(
    tableName = "pages",
    foreignKeys = [ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("documentId", "number", unique = true), Index("carId")],
)
data class DocumentPage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val carId: String,
    /** Starts at 1, as printed in a PDF viewer. */
    val number: Int,
    val text: String,
    /** True when the page probably shows a drawing, diagram or photo. */
    val hasPicture: Boolean,
)

/** Full-text index over [DocumentPage]. Room keeps the two in step. unicode61 ignores accents. */
@Entity(tableName = "page_index")
@Fts4(contentEntity = DocumentPage::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
data class PageIndex(val text: String)

enum class ChatRole { OWNER, ASSISTANT }

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val role: ChatRole,
    val text: String,
    val sentAt: Long,
)

/** A document page shown as a picture under an answer. */
@Entity(
    tableName = "message_pages",
    primaryKeys = ["messageId", "position"],
    foreignKeys = [
        ForeignKey(ChatMessage::class, ["id"], ["messageId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("documentId")],
)
data class MessagePage(
    val messageId: Long,
    /** The number the answer uses to cite it, starting at 1. */
    val position: Int,
    val documentId: String,
    val page: Int,
)
