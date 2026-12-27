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
    /** The latest odometer reading, always in kilometres. */
    val odometerKm: Int? = null,
    val unit: DistanceUnit = DistanceUnit.KM,
    /** Two-letter code of the country where the car is registered. */
    val country: String? = null,
    /** Registered as a historic or collector vehicle, which changes the official inspection in many countries. */
    val historic: Boolean = false,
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
    /** Where a website scan found it. Null for the owner's own files. */
    val sourceUrl: String? = null,
    /** The version of [DocumentReader] that read it. */
    @ColumnInfo(defaultValue = "0") val readBy: Int = 0,
    /** A model looked at its pictures and listened to its sound. Only for photos and videos. */
    @ColumnInfo(defaultValue = "0") val studied: Boolean = false,
)

/** A website with reference material for one car. */
@Entity(
    tableName = "websites",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId", "url", unique = true)],
)
data class WebSite(
    @PrimaryKey val id: String,
    val carId: String,
    val url: String,
    val addedAt: Long,
    /** When the last complete scan ended, and how many files it listed. */
    val scannedAt: Long? = null,
    val documentsFound: Int = 0,
) {
    val name get() = url.substringAfter("://").removePrefix("www.").removeSuffix("/")
}

/**
 * A file that a website scan found. The owner chooses which ones to import. An imported file is a [CarDocument] whose
 * `sourceUrl` is this [url].
 */
@Entity(
    tableName = "site_files",
    primaryKeys = ["siteId", "url"],
    foreignKeys = [ForeignKey(WebSite::class, ["id"], ["siteId"], onDelete = ForeignKey.CASCADE)],
)
data class SiteFile(
    val siteId: String,
    val url: String,
    /** Best first, starting at 0. */
    val position: Int,
    val title: String,
    val kind: DocumentKind,
    /** The title of the web page that links to it. */
    val page: String,
    /** Null when the website does not say. */
    val sizeBytes: Long?,
)

/** A PDF summary of a conversation, written on the owner's request. */
@Entity(
    tableName = "notes",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class Note(
    @PrimaryKey val id: String,
    val carId: String,
    /** The maintenance, inspection or service it is about. */
    val title: String,
    /** File name inside this car's notes folder. */
    val fileName: String,
    val pageCount: Int,
    val createdAt: Long,
)

/** The text found on one page of a document. A photo is a single page, and a video has one for each moment. */
@Entity(
    tableName = "pages",
    foreignKeys = [ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("documentId", "number", unique = true), Index("carId")],
)
data class DocumentPage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val carId: String,
    /** Starts at 1, as printed in a PDF viewer. In a video it is the second, see [VideoReader.page]. */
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

/** One thread of questions about one car. */
@Entity(
    tableName = "conversations",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class Conversation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val title: String,
    /** The owner lets the assistant search the internet in this conversation. */
    val useWeb: Boolean,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(Conversation::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId")],
)
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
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

/** A drawing or photo from a web page, shown under an answer and kept on the phone. */
@Entity(
    tableName = "message_pictures",
    primaryKeys = ["messageId", "position"],
    foreignKeys = [ForeignKey(ChatMessage::class, ["id"], ["messageId"], onDelete = ForeignKey.CASCADE)],
)
data class MessagePicture(
    val messageId: Long,
    val position: Int,
    /** The number the answer uses to cite the web page. */
    val source: Int,
    val caption: String,
    /** The web page that shows it. */
    val pageUrl: String,
    /** File name inside this car's folder for web pictures. */
    val fileName: String,
)

/** A web page an answer is based on. Its number continues after the document pages. */
@Entity(
    tableName = "message_links",
    primaryKeys = ["messageId", "position"],
    foreignKeys = [ForeignKey(ChatMessage::class, ["id"], ["messageId"], onDelete = ForeignKey.CASCADE)],
)
data class MessageLink(
    val messageId: Long,
    val position: Int,
    val title: String,
    val url: String,
)
