package com.carangels.app.ui.car

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.EngineState
import com.carangels.app.bills.Follows
import com.carangels.app.bills.WorkLine
import com.carangels.app.data.BillFile
import com.carangels.app.data.Car
import com.carangels.app.data.InspectionFault
import com.carangels.app.data.OutService
import com.carangels.app.data.OutServiceItem
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.WorkKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import java.util.Locale

/** Work that professionals did on one car. */
class OutServiceViewModel(private val carId: String, container: AppContainer) : ViewModel() {
    class State(
        val car: Car,
        /** Newest first. */
        val entries: List<OutServiceWithItems>,
        val timetable: List<ServiceItem>,
        /** Open faults of the last inspection. */
        val faults: List<InspectionFault>,
    ) {
        /** Advice of earlier work that nobody has followed yet. */
        fun advice(except: Long): List<OutServiceItem> = entries.filter { it.service.id != except }.flatMap { it.items }.filter { it.kind == WorkKind.ADVISED && !it.settled }
    }

    /** An entry while the owner fills it in. Numbers are texts, because a field can be empty or half typed. */
    data class Form(
        val id: Long = 0,
        val files: List<BillFile> = emptyList(),
        val described: String = "",
        val billText: String = "",
        val title: String = "",
        val date: LocalDate? = null,
        val distance: String = "",
        val garage: String = "",
        val total: String = "",
        val currency: String = "",
        val work: List<OutServiceItem> = emptyList(),
        /** The bill was read, so the owner can check the result. */
        val read: Boolean = false,
        val services: Set<Long> = emptySet(),
        val faults: Set<Long> = emptySet(),
        val advice: Set<Long> = emptySet(),
        val createdAt: Long = 0,
    )

    private val dao = container.state
    private val garage = container.garage
    private val reader = container.bills
    private val files = container.billFiles
    val pictures = container.pictures

    val state = combine(
        garage.observeCar(carId), dao.observeOutServices(carId), container.service.observeServices(carId), container.service.observeInspections(carId),
    ) { car, entries, services, inspections ->
        car?.let { State(it, entries, services.map { service -> service.item }, inspections.firstOrNull()?.faults.orEmpty().filterNot { fault -> fault.fixed }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val modelReady = container.llm.state.map { it is EngineState.Ready }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.llm.state.value is EngineState.Ready)

    /** The open form, or null. */
    var form by mutableStateOf<Form?>(null)
        private set

    /** The entry shown in full, or null. */
    var opened by mutableStateOf<Long?>(null)
    var importing by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Throwable?>(null)
        private set
    private var job: Job? = null

    init {
        // A form that was open when Android closed the app leaves files behind.
        viewModelScope.launch(Dispatchers.IO) { files.keepBills(carId, dao.observeOutServices(carId).first().flatMap { it.files }.map { it.fileName }.toSet()) }
    }

    fun file(bill: BillFile): File = files.bill(carId, bill)

    /** Where the camera app puts its photo, when the scanner is not there. */
    fun photoPlace(delete: Boolean = true): File = files.billPhoto(delete)

    fun start() {
        problem = null
        form = Form(currency = currency(state.value?.car?.country))
    }

    fun change(change: Form.() -> Form) {
        form = form?.change()
    }

    fun edit(entry: OutServiceWithItems) {
        val service = entry.service
        problem = null
        val unit = state.value?.car?.unit ?: return
        form = Form(
            service.id, entry.files, service.described, service.billText, service.title, service.doneOn, service.odometerKm?.let(unit::fromKm)?.toString().orEmpty(), service.garage,
            service.totalCents?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty(), service.currency.ifEmpty { currency(state.value?.car?.country) }, entry.items, read = true,
            services = entry.records.map { it.itemId }.toSet(), createdAt = service.createdAt,
        )
    }

    /** Closes the form. Pages that only belong to it are deleted. */
    fun cancel() {
        job?.cancel()
        val kept = state.value?.entries.orEmpty().flatMap { it.files }.map { it.fileName }.toSet()
        form = null
        importing = false
        reading = false
        viewModelScope.launch(Dispatchers.IO) { files.keepBills(carId, kept) }
    }

    fun add(sources: List<Uri>) {
        if (sources.isEmpty() || importing) return
        importing = true
        problem = null
        job = viewModelScope.launch {
            for (source in sources) {
                try {
                    val file = reader.import(carId, source)
                    // Another page changes what the bill says.
                    form = form?.let { it.copy(files = it.files + file, billText = "") }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) { // Other apps supply these files and can fail in any way.
                    Log.w(TAG, "A page of the bill was not added", e)
                    problem = e
                }
            }
            importing = false
        }
    }

    fun remove(file: BillFile) = change { copy(files = files - file, billText = "") }

    /** Reads the bill and the words of the owner, and fills in what is still empty. */
    fun read() {
        val current = form ?: return
        val state = state.value ?: return
        if (reading || importing) return
        reading = true
        problem = null
        job = viewModelScope.launch {
            try {
                val text = current.billText.ifEmpty { if (current.files.isEmpty()) "" else reader.text(carId, current.files) }
                val bill = reader.read(state.car, garage.observeSpecs(carId).first(), text, current.described)
                val now = form ?: return@launch
                val work = bill.work.map { OutServiceItem(kind = it.kind, area = it.area, text = it.text) }
                form = now.copy(
                    billText = text, date = now.date ?: bill.date, distance = now.distance.ifEmpty { bill.km?.let(state.car.unit::fromKm)?.toString().orEmpty() },
                    garage = now.garage.ifEmpty { bill.garage }, total = now.total.ifEmpty { bill.totalCents?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty() },
                    currency = bill.currency.ifEmpty { now.currency }, title = now.title.ifEmpty { title(work) }, work = work, read = true,
                ).withFollows(state)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Text recognition can fail in many ways. The owner can still fill in everything.
                Log.w(TAG, "The bill was not read", e)
                problem = e
                form = form?.copy(read = true)
            } finally {
                reading = false
            }
        }
    }

    /** The two most important things, so stamps can be told apart. */
    private fun title(work: List<OutServiceItem>): String =
        work.filter { it.kind != WorkKind.ADVISED }.ifEmpty { work }.sortedBy { it.kind }.take(2).joinToString(", ") { it.text }.take(MAX_TITLE)

    private fun Form.withFollows(state: State): Form {
        val lines = work.map { WorkLine(it.kind, it.area, it.text) }
        return copy(services = Follows.services(lines, state.timetable).sure, faults = Follows.faults(lines, state.faults).sure, advice = Follows.advice(lines, state.advice(id)).sure)
    }

    /** What the owner can tick off with this work: what the app found, and what is ticked already. */
    fun offers(form: Form, state: State): Triple<List<ServiceItem>, List<InspectionFault>, List<OutServiceItem>> {
        val lines = form.work.map { WorkLine(it.kind, it.area, it.text) }
        val services = Follows.services(lines, state.timetable).let { it.sure + it.possible } + form.services
        val faults = Follows.faults(lines, state.faults).let { it.sure + it.possible } + form.faults
        val advice = Follows.advice(lines, state.advice(form.id)).let { it.sure + it.possible } + form.advice
        return Triple(state.timetable.filter { it.id in services }, state.faults.filter { it.id in faults }, state.advice(form.id).filter { it.id in advice })
    }

    fun put(index: Int?, item: OutServiceItem) {
        val state = state.value ?: return
        val before = form ?: return
        val changed = before.copy(work = if (index == null) before.work + item else before.work.toMutableList().also { it[index] = item })
        // What follows from the new line is ticked as well. What the owner unticked before stays so.
        val had = before.copy().withFollows(state)
        val has = changed.withFollows(state)
        form = changed.copy(services = before.services + (has.services - had.services), faults = before.faults + (has.faults - had.faults), advice = before.advice + (has.advice - had.advice))
    }

    fun drop(index: Int) = change { copy(work = work.filterIndexed { at, _ -> at != index }) }

    fun save() {
        val done = form ?: return
        val car = state.value?.car ?: return
        val date = done.date ?: return
        form = null
        val service = OutService(
            done.id, carId, done.title.trim().ifEmpty { title(done.work) }.ifEmpty { done.garage }.trim(), date, done.distance.toIntOrNull()?.let(car.unit::toKm), done.garage.trim(), cents(done.total),
            if (cents(done.total) == null) "" else done.currency, done.described.trim(), done.billText, if (done.createdAt == 0L) System.currentTimeMillis() else done.createdAt,
        )
        viewModelScope.launch {
            opened = dao.save(service, done.work, done.files, done.services, done.faults, done.advice)
            keepOnlySaved()
        }
    }

    fun delete(entry: OutServiceWithItems) {
        opened = null
        viewModelScope.launch {
            dao.deleteOutService(entry.service.id)
            keepOnlySaved()
        }
    }

    private suspend fun keepOnlySaved() = withContext(Dispatchers.IO) { files.keepBills(carId, dao.observeOutServices(carId).first().flatMap { it.files }.map { it.fileName }.toSet()) }

    fun setSettled(item: OutServiceItem, settled: Boolean) {
        viewModelScope.launch { dao.setSettled(item.id, settled) }
    }

    companion object {
        private const val TAG = "OutServiceViewModel"
        private const val MAX_TITLE = 70

        /** "1 250,50" and "1250.5" in hundredths, or null when it is no amount. */
        fun cents(typed: String): Long? {
            val plain = typed.filterNot { it.isWhitespace() || it == '\'' || it == '’' }.ifEmpty { return null }
            // The last mark before one or two digits separates the cents. Others only group the digits.
            val mark = plain.lastIndexOfAny(charArrayOf('.', ',')).takeIf { it >= 0 && plain.length - it - 1 in 1..2 }
            val whole = (if (mark == null) plain else plain.substring(0, mark)).filterNot { it == '.' || it == ',' }
            val rest = if (mark == null) "" else plain.substring(mark + 1)
            if (whole.length > 9 || (whole + rest).any { !it.isDigit() } || (whole + rest).isEmpty()) return null
            return (whole.ifEmpty { "0" }).toLong() * 100 + rest.padEnd(2, '0').toLong()
        }

        private fun currency(country: String?): String = try {
            country?.let { Currency.getInstance(Locale.Builder().setRegion(it).build())?.currencyCode }.orEmpty()
        } catch (_: IllegalArgumentException) {
            ""
        }
    }
}
