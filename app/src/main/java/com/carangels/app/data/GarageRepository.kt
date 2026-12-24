package com.carangels.app.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class GarageRepository(
    private val dao: GarageDao,
    private val files: GarageFiles,
) {
    fun observeCars(): Flow<List<CarWithCount>> = dao.observeCars()
    fun observeCar(carId: String): Flow<Car?> = dao.observeCar(carId)
    fun observeDocuments(carId: String): Flow<List<CarDocument>> = dao.observeDocuments(carId)
    fun observeMessages(carId: String): Flow<List<ChatMessage>> = dao.observeMessages(carId)

    suspend fun car(carId: String): Car? = dao.car(carId)

    fun photoFile(car: Car): File? = files.photo(car)
    fun documentFile(document: CarDocument): File = files.document(document)

    /** Saves the car. When [newPhoto] is given it is copied in and replaces the current photo. */
    suspend fun saveCar(car: Car, newPhoto: Uri?) = withContext(Dispatchers.IO) {
        if (newPhoto == null) {
            dao.saveCar(car)
        } else {
            dao.saveCar(car.copy(photo = files.importPhoto(car.id, newPhoto)))
            car.photo?.let { files.deletePhoto(car.id, it) }
        }
    }

    suspend fun deleteCar(carId: String) = withContext(Dispatchers.IO) {
        dao.deleteCar(carId)
        files.deleteCar(carId)
    }

    suspend fun addDocument(carId: String, source: Uri) = withContext(Dispatchers.IO) {
        dao.addDocument(files.importDocument(carId, source))
    }

    suspend fun deleteDocument(document: CarDocument) = withContext(Dispatchers.IO) {
        dao.deleteDocument(document)
        files.document(document).delete()
    }

    suspend fun addMessage(carId: String, role: ChatRole, text: String) =
        dao.addMessage(ChatMessage(carId = carId, role = role, text = text, sentAt = System.currentTimeMillis()))
}
