package com.carangels.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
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

enum class DocumentKind { PDF, IMAGE, VIDEO }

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
)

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
