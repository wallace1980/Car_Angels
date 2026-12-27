package com.carangels.app.ui.garage

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.EngineState
import com.carangels.app.data.Car
import com.carangels.app.data.CarLimitException
import com.carangels.app.data.CarSpec
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.FoundPhoto
import com.carangels.app.data.HomeCountry
import com.carangels.app.data.NewPhoto
import com.carangels.app.data.PhotosBusyException
import com.carangels.app.data.SpecField
import com.carangels.app.data.SpecGroup
import com.carangels.app.service.FoundSpec
import com.carangels.app.service.FoundSpecs
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONException

class EditCarViewModel(
    carId: String?,
    container: AppContainer,
) : ViewModel() {
    private val garage = container.garage
    private val finder = container.photoFinder
    private val phoneCountry = container.language.phoneCountry
    private val specFinder = container.specFinder
    private val llm = container.llm
    private val lastModel: File? = container.models.models.value.let { all -> all.find { it.name == container.aiSettings.lastModel } ?: all.firstOrNull() }

    val isNew = carId == null
    var car by mutableStateOf(newCar(carId ?: UUID.randomUUID().toString()))
        private set

    /** The odometer as typed, in the car's unit. */
    var odometer by mutableStateOf("")
        private set
    val specs = mutableStateMapOf<SpecField, String>()

    var newPhoto by mutableStateOf<NewPhoto?>(null)
        private set
    var foundPhotos by mutableStateOf(emptyList<FoundPhoto>())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchMessage by mutableStateOf<SearchMessage?>(null)
        private set
    private var search: Job? = null

    var finished by mutableStateOf(false)
        private set
    var deleted by mutableStateOf(false)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    private var busy by mutableStateOf(!isNew)

    /** The number of cars allowed, when it stopped this one from being saved. */
    var fullAt by mutableStateOf<Int?>(null)
        private set

    fun closeFull() {
        fullAt = null
    }

    val canSave get() = car.name.isNotBlank() && !busy
    val savedPhoto: File? get() = garage.photoFile(car)

    enum class SearchMessage { NOTHING, BUSY, OFFLINE }

    init {
        if (carId != null) {
            viewModelScope.launch {
                garage.car(carId)?.let {
                    car = it
                    showOdometer()
                }
                garage.observeSpecs(carId).first().forEach { specs[it.field] = it.value }
                busy = false
                if (car.photo == null) findPhotos()
            }
        }
    }

    fun edit(changed: Car) {
        val renamed = changed.make != car.make || changed.model != car.model || changed.year != car.year
        car = changed
        // Looks for photos once the owner stops typing. A photo already on the stamp is never replaced by itself.
        if (renamed && car.photo == null) findPhotos(wait = 1200)
    }

    fun editOdometer(typed: String) {
        odometer = typed.filter(Char::isDigit).take(7)
        car = car.copy(odometerKm = odometer.toIntOrNull()?.let(car.unit::toKm))
    }

    /** Moving the car to another country also sets the unit used there. An imported car can be set back by hand. */
    fun chooseCountry(country: String?) {
        car = car.copy(country = country)
        chooseUnit(HomeCountry.unitFor(country))
    }

    /** The distance stays the same. Only the number changes. */
    fun chooseUnit(unit: DistanceUnit) {
        car = car.copy(unit = unit)
        showOdometer()
    }

    private fun showOdometer() {
        odometer = car.odometerKm?.let(car.unit::fromKm)?.toString().orEmpty()
    }

    fun findPhotos(wait: Long = 0) {
        search?.cancel()
        searching = false
        if (car.make.isBlank() || car.model.isBlank()) return
        search = viewModelScope.launch {
            delay(wait)
            searching = true
            searchMessage = null
            try {
                foundPhotos = finder.find(car.make.trim(), car.model.trim(), car.year)
                if (foundPhotos.isEmpty()) searchMessage = SearchMessage.NOTHING
                if (car.photo == null && newPhoto !is NewPhoto.Own) newPhoto = foundPhotos.firstOrNull()?.let(NewPhoto::Found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: PhotosBusyException) {
                Log.w("EditCar", "Photo service is busy: ${e.message}")
                searchMessage = SearchMessage.BUSY
            } catch (e: IOException) {
                Log.w("EditCar", "Photo search failed", e)
                searchMessage = SearchMessage.OFFLINE
            } catch (_: JSONException) {
                searchMessage = SearchMessage.OFFLINE
            } finally {
                searching = false
            }
        }
    }

    /** What the assistant is doing to fill in the technical details. */
    sealed interface Fill {
        data object Loading : Fill
        data class Running(val group: SpecGroup, val part: Int, val parts: Int) : Fill
        data class Found(val result: FoundSpecs) : Fill
        data class Failed(val reason: Throwable) : Fill
    }

    val engine = llm.state
    val hasModel get() = lastModel != null
    var fill by mutableStateOf<Fill?>(null)
        private set
    var fillFromWeb by mutableStateOf(true)
    private var filling: Job? = null

    /** The car has to be known before anything can be looked up. */
    val canFill get() = car.make.isNotBlank() && car.model.isNotBlank()

    /** Looks up the fields that are still empty. */
    fun fillSpecs() {
        if (fill is Fill.Running || fill == Fill.Loading) return
        val model = lastModel ?: return
        filling = viewModelScope.launch {
            fill = try {
                if (llm.state.value !is EngineState.Ready) {
                    fill = Fill.Loading
                    llm.load(model)
                    (llm.state.value as? EngineState.Failed)?.let { throw it.reason }
                }
                val empty = SpecField.entries.filter { specs[it].isNullOrBlank() }.toSet()
                Fill.Found(specFinder.find(car.trimmed(), empty, car.engine.isBlank(), fillFromWeb) { group, part, parts -> fill = Fill.Running(group, part, parts) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // The model and websites can fail in many ways.
                Log.w("EditCar", "Could not look up the details", e)
                Fill.Failed(e)
            }
        }
    }

    fun closeFill() {
        filling?.cancel()
        fill = null
    }

    /** Puts the details the owner ticked into the form. They are only stored when the car is saved. */
    fun accept(chosen: List<FoundSpec>) {
        fill = null
        for (spec in chosen) if (spec.field == null) car = car.copy(engine = spec.value) else specs[spec.field] = spec.value
    }

    fun usePhoto(photo: NewPhoto) {
        newPhoto = photo
    }

    fun save() {
        busy = true
        viewModelScope.launch {
            try {
                val filled = specs.filterValues { it.isNotBlank() }.map { (field, value) -> CarSpec(car.id, field, value.trim()) }
                garage.saveCar(car.trimmed(), filled, newPhoto)
                finished = true
            } catch (e: IOException) {
                error = e
                busy = false
            } catch (_: CarLimitException) {
                fullAt = garage.maxCars
                busy = false
            }
        }
    }

    fun delete() {
        busy = true
        viewModelScope.launch {
            garage.deleteCar(car.id)
            deleted = true
        }
    }

    private fun newCar(id: String) = phoneCountry.let { country ->
        Car(id = id, name = "", country = country, unit = HomeCountry.unitFor(country), createdAt = System.currentTimeMillis())
    }

    private fun Car.trimmed() = copy(
        name = name.trim(),
        make = make.trim(),
        model = model.trim(),
        engine = engine.trim(),
        chassisNumber = chassisNumber.trim(),
        description = description.trim(),
    )
}
