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
import com.carangels.app.service.CarJob
import com.carangels.app.service.Due
import com.carangels.app.service.FindStep
import com.carangels.app.service.FoundService
import com.carangels.app.service.FoundServices
import com.carangels.app.service.InspectionRule
import com.carangels.app.service.InspectionRules
import com.carangels.app.service.ServicePlan
import com.carangels.app.service.ServiceText
import com.carangels.app.service.Timetable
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
        val byDistance: Timetable?,
        val byDate: Timetable?,
    )

    /** What a search for services is doing. */
    sealed interface Search {
        data class Running(val step: FindStep) : Search
        data class Found(val result: FoundServices) : Search
        data class Failed(val reason: Throwable) : Search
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
        val plan = ServicePlan.of(services, car.odometerKm, kmPerYear, today)
        State(
            car, plan, readings, kmPerYear, inspections, rule,
            InspectionRules.nextDue(inspections.firstOrNull()?.inspection, rule, today),
            Timetable.byDistance(car, ServicePlan.byImportance(plan)), Timetable.byDate(ServicePlan.byImportance(plan), kmPerYear, today),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val modelReady = container.llm.state.map { it is EngineState.Ready }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.llm.state.value is EngineState.Ready)

    var search by mutableStateOf<Search?>(null)
        private set
    private var searching: Job? = null

    /** Whether the web may complete what the documents say. */
    var useWeb by mutableStateOf(true)

    /** Builds the timetable from the documents, and from the web when [useWeb] is on. */
    fun find() {
        if (search is Search.Running) return
        search = Search.Running(FindStep.Choosing)
        searching = viewModelScope.launch {
            search = try {
                val car = checkNotNull(garage.car(carId))
                val result = finder.find(car, useWeb) { search = Search.Running(it) }
                Search.Found(FoundServices(result.services.filter(::isNews), result.webFailed))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ServiceViewModel", "Search failed", e)
                Search.Failed(e)
            }
        }
    }

    /** Whether a service is not in the timetable yet, or finally gives the real interval of one that has a usual one. */
    private fun isNews(found: FoundService): Boolean {
        val same = sameAs(found) ?: return true
        return same.usual && !found.usual
    }

    private fun sameAs(found: FoundService): ServiceItem? = state.value?.plan.orEmpty().map { it.service.item }.find {
        ServiceText.key(it.title) == ServiceText.key(found.task.title) || (it.usual || found.usual) && found.job != null && CarJob.of(it.title) == found.job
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
        val items = services.map { it.toItem(carId, before = sameAs(it)?.takeIf(ServiceItem::usual)) }
        viewModelScope.launch { items.forEach { dao.saveItem(it) } }
    }

    // DIY notes

    /** What the notes being written are doing, by service. */
    val noteStates = container.serviceNotes.states
    private val serviceNotes = container.serviceNotes
    val noteFile = garage::noteFile

    /** The service whose note opens as soon as it is written, with the note it has now. */
    var awaited by mutableStateOf<Pair<Long, String?>?>(null)

    /** Writes the note of a service, also when it has one already. */
    fun writeNote(item: ServiceItem) {
        awaited = item.id to item.noteId
        serviceNotes.request(carId, item.id, useWeb)
    }

    fun writeMissingNotes() {
        awaited = null
        state.value?.plan.orEmpty().let(ServicePlan::byImportance).map { it.service.item }.filter { it.noteId == null }.forEach { serviceNotes.request(carId, it.id, useWeb) }
    }

    fun stopNote(item: ServiceItem) = serviceNotes.cancel(item.id)

    fun save(item: ServiceItem) {
        viewModelScope.launch { dao.saveItem(item.copy(carId = carId)) }
    }

    fun delete(item: ServiceItem) {
        serviceNotes.cancel(item.id)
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
