package com.carangels.app.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class ServiceWithRecords(
    @Embedded val item: ServiceItem,
    @Relation(parentColumn = "id", entityColumn = "itemId") val records: List<ServiceRecord>,
    @Relation(parentColumn = "documentId", entityColumn = "id") val document: CarDocument?,
    @Relation(parentColumn = "noteId", entityColumn = "id") val note: Note? = null,
) {
    val last: ServiceRecord? get() = records.maxByOrNull { it.doneOn }
}

data class InspectionWithFaults(
    @Embedded val inspection: Inspection,
    @Relation(parentColumn = "id", entityColumn = "inspectionId") val faults: List<InspectionFault>,
)

/** Services, odometer readings and official inspections. */
@Dao
abstract class ServiceDao {
    @Transaction
    @Query("SELECT * FROM service_items WHERE carId = :carId ORDER BY title")
    abstract fun observeServices(carId: String): Flow<List<ServiceWithRecords>>

    @Upsert
    abstract suspend fun saveItem(item: ServiceItem)

    @Query("SELECT * FROM service_items WHERE id = :itemId")
    abstract suspend fun item(itemId: Long): ServiceItem?

    @Query("UPDATE service_items SET noteId = :noteId WHERE id = :itemId")
    abstract suspend fun setNote(itemId: Long, noteId: String)

    @Query("DELETE FROM service_items WHERE id = :itemId")
    abstract suspend fun deleteItem(itemId: Long)

    @Insert
    protected abstract suspend fun insertRecord(record: ServiceRecord)

    @Query("DELETE FROM service_records WHERE id = :recordId")
    abstract suspend fun deleteRecord(recordId: Long)

    @Query("SELECT * FROM odometer WHERE carId = :carId ORDER BY readOn")
    abstract fun observeOdometer(carId: String): Flow<List<OdometerReading>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertReading(reading: OdometerReading)

    @Query(
        "UPDATE cars SET odometerKm = (SELECT km FROM odometer WHERE carId = :carId ORDER BY readOn DESC LIMIT 1) " +
            "WHERE id = :carId",
    )
    protected abstract suspend fun useLatestReading(carId: String)

    /** The car always shows its most recent reading, also when an older one is added later. */
    @Transaction
    open suspend fun addReading(reading: OdometerReading) {
        insertReading(reading)
        useLatestReading(reading.carId)
    }

    @Query("DELETE FROM odometer WHERE carId = :carId AND readOn = :date")
    protected abstract suspend fun deleteReadingOn(carId: String, date: LocalDate)

    @Transaction
    open suspend fun deleteReading(reading: OdometerReading) {
        deleteReadingOn(reading.carId, reading.readOn)
        useLatestReading(reading.carId)
    }

    @Transaction
    open suspend fun addRecord(carId: String, record: ServiceRecord) {
        insertRecord(record)
        record.odometerKm?.let { addReading(OdometerReading(carId, record.doneOn, it)) }
    }

    @Transaction
    @Query("SELECT * FROM inspections WHERE carId = :carId ORDER BY inspectedOn DESC, id DESC")
    abstract fun observeInspections(carId: String): Flow<List<InspectionWithFaults>>

    @Insert
    protected abstract suspend fun insertInspection(inspection: Inspection): Long

    @Insert
    protected abstract suspend fun insertFaults(faults: List<InspectionFault>)

    @Transaction
    open suspend fun addInspection(inspection: Inspection, faults: List<InspectionFault>) {
        val id = insertInspection(inspection)
        insertFaults(faults.map { it.copy(inspectionId = id) })
        inspection.odometerKm?.let { addReading(OdometerReading(inspection.carId, inspection.inspectedOn, it)) }
    }

    @Query("DELETE FROM inspections WHERE id = :inspectionId")
    abstract suspend fun deleteInspection(inspectionId: Long)

    @Query("UPDATE inspection_faults SET fixed = :fixed WHERE id = :faultId")
    abstract suspend fun setFixed(faultId: Long, fixed: Boolean)

    @Query("UPDATE cars SET historic = :historic WHERE id = :carId")
    abstract suspend fun setHistoric(carId: String, historic: Boolean)
}
