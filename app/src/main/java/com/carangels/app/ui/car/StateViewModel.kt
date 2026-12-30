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
import com.carangels.app.data.CarArea
import com.carangels.app.data.PointLevel
import com.carangels.app.data.StatePoint
import com.carangels.app.data.StateReport
import com.carangels.app.state.CarCondition
import com.carangels.app.state.Fact
import com.carangels.app.state.Point
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The state of one whole car. */
class StateViewModel(private val carId: String, container: AppContainer) : ViewModel() {
    /** @param upToDate false when something changed since the summary was written */
    class State(val car: Car, val condition: CarCondition, val report: StateReport?, val upToDate: Boolean, val hidden: List<StatePoint>)

    private val dao = container.state
    private val writer = container.stateWriter

    val state = combine(container.garage.observeCar(carId), container.conditions.observe(carId), dao.observeReport(carId), dao.observePoints(carId)) { car, condition, report, own ->
        car?.let { State(it, condition, report, report?.basis == writer.basis(condition), own.filter { point -> point.hidden }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val modelReady = container.llm.state.map { it is EngineState.Ready }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.llm.state.value is EngineState.Ready)

    var writing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    fun write() {
        val now = state.value ?: return
        if (writing) return
        writing = true
        problem = null
        job = viewModelScope.launch {
            try {
                writer.write(now.car, now.condition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // The model can fail in many ways.
                Log.w("StateViewModel", "No summary", e)
                problem = e
            } finally {
                writing = false
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun add(area: CarArea, level: PointLevel, text: String) = save(StatePoint(carId = carId, area = area, level = level, text = text, notedOn = LocalDate.now()))

    /** Changes a point. For one that the app made, the owner's version stands in its place. */
    fun change(point: Point, area: CarArea, level: PointLevel, text: String) =
        save(StatePoint(point.own?.id ?: 0, carId, area, level, text, LocalDate.now(), replaces = if (point.fact == Fact.Own) null else point.key))

    /** Deletes the owner's point, or hides one of the app. */
    fun remove(point: Point, title: String) {
        if (point.fact != Fact.Own) return save(StatePoint(point.own?.id ?: 0, carId, point.area, point.level, title, LocalDate.now(), replaces = point.key, hidden = true))
        viewModelScope.launch { point.own?.let { dao.deletePoint(it.id) } }
    }

    /** Back to what the app says. */
    fun restore(own: StatePoint) {
        viewModelScope.launch { dao.deletePoint(own.id) }
    }

    private fun save(point: StatePoint) {
        viewModelScope.launch { dao.savePoint(point) }
    }
}
