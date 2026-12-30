package com.carangels.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/** A regular job, due after a distance, a time, or whichever comes first. */
@Entity(
    tableName = "service_items",
    foreignKeys = [
        ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CarDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(Note::class, ["id"], ["noteId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("carId"), Index("documentId"), Index("noteId")],
)
data class ServiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val title: String,
    val everyKm: Int? = null,
    val everyMonths: Int? = null,
    /** Where the interval comes from: a page of a document, a web page, or neither when the owner typed it. */
    val documentId: String? = null,
    val page: Int? = null,
    val url: String? = null,
    /** The interval is a usual one for cars of this age. No document or web page gave one. */
    @ColumnInfo(defaultValue = "0") val usual: Boolean = false,
    /** The PDF that explains how to do the job. Null until it is written, or after the owner deleted it. */
    val noteId: String? = null,
)

/** One time a job was done. */
@Entity(
    tableName = "service_records",
    foreignKeys = [
        ForeignKey(ServiceItem::class, ["id"], ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(OutService::class, ["id"], ["outServiceId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("itemId"), Index("outServiceId")],
)
data class ServiceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val doneOn: LocalDate,
    val odometerKm: Int? = null,
    val note: String = "",
    /** The work of a garage it was part of. Null when the owner logged it alone. */
    val outServiceId: Long? = null,
)

@Entity(
    tableName = "odometer",
    primaryKeys = ["carId", "readOn"],
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
)
data class OdometerReading(
    val carId: String,
    val readOn: LocalDate,
    val km: Int,
)

enum class InspectionResult { PASSED, FAILED }

/** One official inspection, such as the French "contrôle technique" or the British MOT. */
@Entity(
    tableName = "inspections",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class Inspection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val inspectedOn: LocalDate,
    val odometerKm: Int? = null,
    val result: InspectionResult,
    /** The date printed on the certificate. */
    val validUntil: LocalDate? = null,
)

/** Mildest first. The three levels used by inspections in the European Union and the United Kingdom. */
enum class FaultLevel { MINOR, MAJOR, DANGEROUS }

@Entity(
    tableName = "inspection_faults",
    foreignKeys = [ForeignKey(Inspection::class, ["id"], ["inspectionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("inspectionId")],
)
data class InspectionFault(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val inspectionId: Long,
    val description: String,
    val level: FaultLevel,
    val fixed: Boolean = false,
)
