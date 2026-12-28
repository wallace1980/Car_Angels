package com.carangels.app.guide

import android.util.Log
import com.carangels.app.data.ServiceDao
import com.carangels.app.notes.NoteWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Writes the DIY notes of services, one after the other. It goes on while the owner looks at other screens. */
class ServiceNotes(private val writer: NoteWriter, private val service: ServiceDao, private val scope: CoroutineScope) {
    sealed interface State {
        data object Waiting : State
        data class Writing(val done: Int, val all: Int) : State
        data class Failed(val reason: Throwable) : State
    }

    private val _states = MutableStateFlow<Map<Long, State>>(emptyMap())

    /** By service. A service without a state has its note, or was not asked for. */
    val states: StateFlow<Map<Long, State>> = _states.asStateFlow()

    /** The model writes one text at a time. */
    private val turn = Mutex()
    private val jobs = HashMap<Long, Job>()

    /** Also writes a new note for a service that has one. The old one stays with the notes of the car. */
    @Synchronized
    fun request(carId: String, itemId: Long, useWeb: Boolean) {
        if (jobs[itemId]?.isActive == true) return
        set(itemId, State.Waiting)
        jobs[itemId] = scope.launch {
            try {
                turn.withLock {
                    val item = service.item(itemId) ?: return@withLock
                    val note = writer.writeFor(carId, item, useWeb) { done, all -> set(itemId, State.Writing(done, all)) }
                    service.setNote(itemId, note.id)
                }
                set(itemId, null)
            } catch (e: CancellationException) {
                set(itemId, null)
                throw e
            } catch (e: Exception) { // The model, the web and Android's PDF writer can fail in many ways.
                Log.w("ServiceNotes", "No note", e)
                set(itemId, State.Failed(e))
            }
        }
    }

    @Synchronized
    fun cancel(itemId: Long) {
        jobs.remove(itemId)?.cancel()
        set(itemId, null)
    }

    private fun set(itemId: Long, state: State?) = _states.update { if (state == null) it - itemId else it + (itemId to state) }
}
