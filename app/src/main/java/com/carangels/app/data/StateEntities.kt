package com.carangels.app.data

import androidx.annotation.StringRes
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.carangels.app.R
import java.time.LocalDate

/** The main sections of a car. Names are stored in the database: add areas freely, but do not rename them. */
enum class CarArea(@StringRes val label: Int) {
    ENGINE(R.string.area_engine),
    FLUIDS(R.string.area_fluids),
    GEARBOX(R.string.area_gearbox),
    BRAKES(R.string.area_brakes),
    CHASSIS(R.string.area_chassis),
    TYRES(R.string.area_tyres),
    ELECTRICS(R.string.area_electrics),
    BODYWORK(R.string.area_bodywork),
    EXTERIOR(R.string.area_exterior),
    INTERIOR(R.string.area_interior),

    /** The car as a whole, such as its papers and inspections. */
    GENERAL(R.string.area_general),
}

/** What a garage did with a part. */
enum class WorkKind(@StringRes val label: Int) {
    REPLACED(R.string.work_replaced),
    REPAIRED(R.string.work_repaired),
    SERVICED(R.string.work_serviced),
    CHECKED(R.string.work_checked),

    /** Not done. The garage says that it has to be done. */
    ADVISED(R.string.work_advised),
}

/** Work that a professional did on the car. */
@Entity(
    tableName = "out_services",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId")],
)
data class OutService(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val title: String,
    val doneOn: LocalDate,
    val odometerKm: Int? = null,
    val garage: String = "",
    /** In hundredths of [currency], so sums stay exact. */
    val totalCents: Long? = null,
    /** Three letters, such as EUR. Empty when the bill does not say. */
    val currency: String = "",
    /** What the owner wrote about the work. */
    val described: String = "",
    /** What text recognition read on the bill. */
    val billText: String = "",
    val createdAt: Long,
)

/** One line of the work, such as "Front brake discs, replaced". */
@Entity(
    tableName = "out_service_items",
    foreignKeys = [ForeignKey(OutService::class, ["id"], ["outServiceId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("outServiceId")],
)
data class OutServiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outServiceId: Long = 0,
    val position: Int = 0,
    val kind: WorkKind,
    val area: CarArea,
    val text: String,
    /** Advice that was followed later. Has no meaning for the other kinds. */
    @ColumnInfo(defaultValue = "0") val settled: Boolean = false,
)

/** A page or file of a bill, kept in the car's folder. It is no document, so it does not count against their limit. */
@Entity(
    tableName = "bill_files",
    foreignKeys = [ForeignKey(OutService::class, ["id"], ["outServiceId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("outServiceId")],
)
data class BillFile(
    @PrimaryKey val id: String,
    val outServiceId: Long = 0,
    val position: Int = 0,
    /** File name inside this car's folder for bills. */
    val fileName: String,
    val mimeType: String,
    val kind: DocumentKind,
    val pageCount: Int,
)

/** How a part of the car is. Best first, so the worst of several is the largest. Names are stored in the database. */
enum class PointLevel(@StringRes val label: Int) {
    /** Nothing is known. */
    UNKNOWN(R.string.level_unknown),
    GOOD(R.string.level_good),
    WATCH(R.string.level_watch),
    ACT(R.string.level_act),
    URGENT(R.string.level_urgent),
}

/**
 * A point the owner put into the state of the car, or their correction of one the app made.
 *
 * @param replaces the key of the app's point that this one stands for. The key holds the situation, so when that
 * changes, for example after the next inspection, the app's own point is back.
 */
@Entity(
    tableName = "state_points",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("carId", "replaces", unique = true)],
)
data class StatePoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: String,
    val area: CarArea,
    val level: PointLevel,
    val text: String,
    val notedOn: LocalDate,
    val replaces: String? = null,
    /** The owner removed the app's point. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

/** The assistant's summary of the state of a car. */
@Entity(
    tableName = "state_reports",
    foreignKeys = [ForeignKey(Car::class, ["id"], ["carId"], onDelete = ForeignKey.CASCADE)],
)
data class StateReport(
    @PrimaryKey val carId: String,
    val text: String,
    val writtenAt: Long,
    /** Stands for the points it was written from. When they change, the summary is out of date. */
    val basis: String,
)
