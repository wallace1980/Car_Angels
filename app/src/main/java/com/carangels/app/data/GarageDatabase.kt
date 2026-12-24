package com.carangels.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Database(entities = [Car::class, CarDocument::class, ChatMessage::class], version = 1)
abstract class GarageDatabase : RoomDatabase() {
    abstract fun dao(): GarageDao

    companion object {
        fun open(context: Context): GarageDatabase =
            Room.databaseBuilder(context, GarageDatabase::class.java, "garage.db").build()
    }
}

/** Every document and message query takes a car id, so one car's material cannot leak into another's. */
@Dao
interface GarageDao {
    @Query(
        "SELECT cars.*, (SELECT COUNT(*) FROM documents WHERE documents.carId = cars.id) AS documentCount " +
            "FROM cars ORDER BY createdAt",
    )
    fun observeCars(): Flow<List<CarWithCount>>

    @Query("SELECT * FROM cars WHERE id = :carId")
    fun observeCar(carId: String): Flow<Car?>

    @Query("SELECT * FROM cars WHERE id = :carId")
    suspend fun car(carId: String): Car?

    @Upsert
    suspend fun saveCar(car: Car)

    @Query("DELETE FROM cars WHERE id = :carId")
    suspend fun deleteCar(carId: String)

    @Query("SELECT * FROM documents WHERE carId = :carId ORDER BY addedAt DESC")
    fun observeDocuments(carId: String): Flow<List<CarDocument>>

    @Insert
    suspend fun addDocument(document: CarDocument)

    @Delete
    suspend fun deleteDocument(document: CarDocument)

    @Query("SELECT * FROM messages WHERE carId = :carId ORDER BY id")
    fun observeMessages(carId: String): Flow<List<ChatMessage>>

    @Insert
    suspend fun addMessage(message: ChatMessage)
}
