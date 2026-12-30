package com.carangels.app.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class OutServiceWithItems(
    @Embedded val service: OutService,
    @Relation(parentColumn = "id", entityColumn = "outServiceId") val unorderedItems: List<OutServiceItem>,
    @Relation(parentColumn = "id", entityColumn = "outServiceId") val unorderedFiles: List<BillFile>,
    /** The services of the timetable that this work covered. */
    @Relation(parentColumn = "id", entityColumn = "outServiceId") val records: List<ServiceRecord>,
) {
    val items get() = unorderedItems.sortedBy { it.position }
    val files get() = unorderedFiles.sortedBy { it.position }
}

/** Work done by professionals, and the state of the whole car. */
@Dao
abstract class StateDao {
    @Transaction
    @Query("SELECT * FROM out_services WHERE carId = :carId ORDER BY doneOn DESC, id DESC")
    abstract fun observeOutServices(carId: String): Flow<List<OutServiceWithItems>>

    @Transaction
    @Query("SELECT * FROM out_services WHERE id = :id")
    abstract suspend fun outService(id: Long): OutServiceWithItems?

    @Insert
    protected abstract suspend fun insertOutService(service: OutService): Long

    @Update
    protected abstract suspend fun updateOutService(service: OutService)

    @Insert
    protected abstract suspend fun insertItems(items: List<OutServiceItem>)

    @Query("DELETE FROM out_service_items WHERE outServiceId = :id")
    protected abstract suspend fun deleteItems(id: Long)

    @Insert
    protected abstract suspend fun insertFiles(files: List<BillFile>)

    @Query("DELETE FROM bill_files WHERE outServiceId = :id")
    protected abstract suspend fun deleteFiles(id: Long)

    @Insert
    protected abstract suspend fun insertRecords(records: List<ServiceRecord>)

    @Query("DELETE FROM service_records WHERE outServiceId = :id")
    protected abstract suspend fun deleteRecords(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertReading(reading: OdometerReading)

    @Query("DELETE FROM odometer WHERE carId = :carId AND readOn = :date AND km = :km")
    protected abstract suspend fun deleteReading(carId: String, date: LocalDate, km: Int)

    @Query("UPDATE cars SET odometerKm = (SELECT km FROM odometer WHERE carId = :carId ORDER BY readOn DESC LIMIT 1) WHERE id = :carId")
    protected abstract suspend fun useLatestReading(carId: String)

    @Query("UPDATE inspection_faults SET fixed = 1 WHERE id IN (:ids)")
    protected abstract suspend fun fixFaults(ids: Set<Long>)

    @Query("UPDATE out_service_items SET settled = :settled WHERE id = :itemId")
    abstract suspend fun setSettled(itemId: Long, settled: Boolean)

    @Query("UPDATE out_service_items SET settled = 1 WHERE id IN (:ids)")
    protected abstract suspend fun settle(ids: Set<Long>)

    /**
     * Saves new or changed work with everything that follows from it.
     *
     * @param services the services of the timetable that were done with it
     * @param faults the faults of official inspections that it repaired
     * @param advice the items of earlier work whose advice it followed
     * @return its id
     */
    @Transaction
    open suspend fun save(
        service: OutService, items: List<OutServiceItem>, files: List<BillFile>, services: Set<Long> = emptySet(), faults: Set<Long> = emptySet(), advice: Set<Long> = emptySet(),
    ): Long {
        val before = if (service.id == 0L) null else outService(service.id)?.service
        val id = if (before == null) insertOutService(service.copy(id = 0)) else service.id.also { updateOutService(service) }
        deleteItems(id)
        insertItems(items.mapIndexed { index, it -> it.copy(id = 0, outServiceId = id, position = index) })
        deleteFiles(id)
        insertFiles(files.mapIndexed { index, it -> it.copy(outServiceId = id, position = index) })
        deleteRecords(id)
        insertRecords(services.map { ServiceRecord(itemId = it, doneOn = service.doneOn, odometerKm = service.odometerKm, note = service.garage, outServiceId = id) })
        // A mistake in the date or the distance would stay in the history of the odometer.
        if (before?.odometerKm != null && (before.odometerKm != service.odometerKm || before.doneOn != service.doneOn)) deleteReading(service.carId, before.doneOn, before.odometerKm)
        service.odometerKm?.let { insertReading(OdometerReading(service.carId, service.doneOn, it)) }
        if (service.odometerKm != null || before?.odometerKm != null) useLatestReading(service.carId)
        fixFaults(faults)
        settle(advice)
        return id
    }

    @Query("DELETE FROM out_services WHERE id = :id")
    abstract suspend fun deleteOutService(id: Long)

    // State

    @Query("SELECT * FROM state_points WHERE carId = :carId ORDER BY id")
    abstract fun observePoints(carId: String): Flow<List<StatePoint>>

    /** A correction takes the place of an earlier one of the same point. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun savePoint(point: StatePoint)

    @Query("DELETE FROM state_points WHERE id = :pointId")
    abstract suspend fun deletePoint(pointId: Long)

    @Query("SELECT * FROM state_reports WHERE carId = :carId")
    abstract fun observeReport(carId: String): Flow<StateReport?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun saveReport(report: StateReport)
}
