package com.carangels.app.ui.car

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.EngineState
import com.carangels.app.data.Car
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.InspectionWithFaults
import com.carangels.app.data.OdometerReading
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ServiceRecord
import com.carangels.app.service.Due
import com.carangels.app.service.FoundService
import com.carangels.app.service.InspectionRule
import com.carangels.app.service.InspectionRules
import com.carangels.app.service.ServicePlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Services, odometer and inspections of one car. */
class ServiceViewModel(private val carId: String, container: AppContainer) : ViewModel() {
    class State(
        val car: Car,
        val plan: List<Due>,
        val readings: List<OdometerReading>,
        val kmPerYear: Int?,
        val inspections: List<InspectionWithFaults>,
        val rule: InspectionRule?,
        val nextInspection: LocalDate?,
    )

    /** What a search for services is doing. */
    sealed interface Search {
        data class Running(val page: Int, val pages: Int) : Search
        data class Found(val services: List<FoundService>) : Search
        data class Failed(val reason: String) : Search
    }

    private val dao = container.service
    private val finder = container.serviceFinder
    val pictures = container.pictures
    private val garage = container.garage
    val file = garage::documentFile

    val state = combine(
        garage.observeCar(carId), dao.observeServices(carId), dao.observeOdometer(carId), dao.observeInspections(carId),
    ) { car, services, readings, inspections ->
        car ?: return@combine null
        val today = LocalDate.now()
        val kmPerYear = ServicePlan.kmPerYear(readings)
        val rule = InspectionRules.forCar(car, today)
        State(
            car, ServicePlan.of(services, car.odometerKm, kmPerYear, today), readings, kmPerYear, inspections, rule,
            InspectionRules.nextDue(inspections.firstOrNull()?.inspection, rule, today),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val modelReady = container.llm.state.map { it is EngineState.Ready }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.llm.state.value is EngineState.Ready)

    var search by mutableStateOf<Search?>(null)
        private set
    private var searching: Job? = null

    fun findInDocuments() = find { car, progress -> finder.inDocuments(car, progress) }

    fun findOnWeb() = find { car, progress -> finder.onWeb(car, progress) }

    private fun find(look: suspend (Car, (Int, Int) -> Unit) -> List<FoundService>) {
        if (search is Search.Running) return
        search = Search.Running(0, 0)
        searching = viewModelScope.launch {
            search = try {
                val car = checkNotNull(garage.car(carId))
                val known = state.value?.plan.orEmpty().map { it.service.item.title.lowercase() }.toSet()
                Search.Found(look(car) { page, pages -> search = Search.Running(page, pages) }.filter { it.task.title.lowercase() !in known })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ServiceViewModel", "Search failed", e)
                Search.Failed(e.message ?: e.toString())
            }
        }
    }

    fun closeSearch() {
        searching?.cancel()
        search = null
    }

    /** For a form that also closes itself after [keep]. */
    fun closeSearchIfShown() {
        if (search is Search.Found) search = null
    }

    fun keep(services: List<FoundService>) {
        search = null
        viewModelScope.launch { services.forEach { dao.saveItem(it.toItem(carId)) } }
    }

    fun save(item: ServiceItem) {
        viewModelScope.launch { dao.saveItem(item.copy(carId = carId)) }
    }

    fun delete(item: ServiceItem) {
        viewModelScope.launch { dao.deleteItem(item.id) }
    }

    fun addRecord(record: ServiceRecord) {
        viewModelScope.launch { dao.addRecord(carId, record) }
    }

    fun deleteRecord(record: ServiceRecord) {
        viewModelScope.launch { dao.deleteRecord(record.id) }
    }

    fun addReading(date: LocalDate, km: Int) {
        viewModelScope.launch { dao.addReading(OdometerReading(carId, date, km)) }
    }

    fun deleteReading(reading: OdometerReading) {
        viewModelScope.launch { dao.deleteReading(reading) }
    }

    fun addInspection(inspection: Inspection, faults: List<InspectionFault>) {
        viewModelScope.launch { dao.addInspection(inspection.copy(carId = carId), faults) }
    }

    fun deleteInspection(inspection: Inspection) {
        viewModelScope.launch { dao.deleteInspection(inspection.id) }
    }

    fun setFixed(fault: InspectionFault, fixed: Boolean) {
        viewModelScope.launch { dao.setFixed(fault.id, fixed) }
    }

    fun setHistoric(historic: Boolean) {
        viewModelScope.launch { dao.setHistoric(carId, historic) }
    }
}
