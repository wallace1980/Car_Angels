package com.carangels.app.ui.car

import android.app.Activity
import android.content.ActivityNotFoundException
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.data.BillFile
import com.carangels.app.data.CarArea
import com.carangels.app.data.DistanceUnit
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.OutServiceItem
import com.carangels.app.data.OutServiceWithItems
import com.carangels.app.data.WorkKind
import com.carangels.app.explain
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.EmptyState
import com.carangels.app.ui.PageViewer
import com.carangels.app.ui.ViewedFile
import com.carangels.app.ui.car.service.DateButton
import com.carangels.app.ui.car.service.FormDialog
import com.carangels.app.ui.car.service.NumberField
import com.carangels.app.ui.car.state.WorkStamp
import com.carangels.app.ui.car.state.accent
import com.carangels.app.ui.car.state.icon
import com.carangels.app.ui.car.state.price
import com.carangels.app.ui.openFile
import com.carangels.app.ui.rememberPage
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

/** Work that professionals did on the car, as an album of stamps. The bill of each one is kept with it. */
@Composable
fun OutServicesTab(viewModel: OutServiceViewModel) {
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val form = viewModel.form
    val opened = state.entries.find { it.service.id == viewModel.opened }
    when {
        form != null -> {
            BackHandler(onBack = viewModel::cancel)
            OutServiceForm(viewModel, form, state)
        }
        opened != null -> {
            BackHandler { viewModel.opened = null }
            Details(viewModel, opened, state.car.unit)
        }
        state.entries.isEmpty() -> EmptyState(
            stringResource(R.string.out_empty_title), stringResource(R.string.out_empty_body), stringResource(R.string.out_add), viewModel::start,
        )
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                Button(viewModel::start, Modifier.fillMaxWidth()) { Text(stringResource(R.string.out_add)) }
                Text(pluralStringResource(R.plurals.out_count, state.entries.size, state.entries.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.entries.forEach { entry -> key(entry.service.id) { WorkStamp(entry, state.car.unit) { viewModel.opened = entry.service.id } } }
            }
        }
    }
}

// The form

@Composable
private fun OutServiceForm(viewModel: OutServiceViewModel, form: OutServiceViewModel.Form, state: OutServiceViewModel.State) {
    val modelReady by viewModel.modelReady.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var viewing by remember { mutableStateOf<BillFile?>(null) }
    val busy = viewModel.reading || viewModel.importing
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Panel(R.string.out_bill) {
                Text(stringResource(R.string.out_bill_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Bills(viewModel, form.files, onOpen = { viewing = it }, onRemove = viewModel::remove)
                AddBill(viewModel, enabled = !busy)
                if (viewModel.importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Panel(R.string.out_described) {
                OutlinedTextField(
                    form.described, { viewModel.change { copy(described = it) } }, Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text(stringResource(R.string.out_described_label)) }, placeholder = { Text(stringResource(R.string.out_described_hint)) },
                )
                if (viewModel.reading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.out_reading))
                } else {
                    val enabled = !busy && (form.files.isNotEmpty() || form.described.isNotBlank())
                    if (form.read) OutlinedButton(viewModel::read, Modifier.fillMaxWidth(), enabled) { Text(stringResource(R.string.out_read_again)) }
                    else Button(viewModel::read, Modifier.fillMaxWidth(), enabled) { Text(stringResource(R.string.out_read)) }
                    if (!modelReady) Text(stringResource(R.string.out_no_model), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                viewModel.problem?.let { Text(explain(it), color = MaterialTheme.colorScheme.error) }
            }
            if (form.read) Result(viewModel, form, state, onEdit = { editing = it })
            val total = form.total.isBlank() || OutServiceViewModel.cents(form.total) != null
            if (form.read) {
                if (form.date == null) Text(stringResource(R.string.out_needs_date), color = MaterialTheme.colorScheme.error)
                Button(viewModel::save, Modifier.fillMaxWidth(), enabled = !busy && total && form.date != null && (form.work.isNotEmpty() || form.title.isNotBlank())) { Text(stringResource(R.string.out_save)) }
            }
            TextButton(viewModel::cancel, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        }
    }
    editing?.let { index ->
        ItemForm(form.work.getOrNull(index), onSave = { viewModel.put(index.takeIf { it in form.work.indices }, it) }, onDismiss = { editing = null })
    }
    viewing?.let { BillViewer(viewModel, it) { viewing = null } }
}

/** What was found, for the owner to correct. */
@Composable
private fun Result(viewModel: OutServiceViewModel, form: OutServiceViewModel.Form, state: OutServiceViewModel.State, onEdit: (Int) -> Unit) {
    Panel(R.string.out_work) {
        Text(stringResource(if (form.work.isEmpty()) R.string.out_work_none else R.string.out_work_check), color = MaterialTheme.colorScheme.onSurfaceVariant)
        form.work.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                ItemRow(item, Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.out_item_edit)) { onEdit(index) })
                IconButton({ viewModel.drop(index) }) { Icon(Icons.Default.Close, stringResource(R.string.out_item_remove, item.text)) }
            }
        }
        OutlinedButton({ onEdit(form.work.size) }) { Text(stringResource(R.string.out_item_add)) }
    }
    Panel(R.string.out_facts) {
        OutlinedTextField(form.title, { viewModel.change { copy(title = it) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.out_title)) })
        DateButton(R.string.date_done, form.date, allowFuture = false) { viewModel.change { copy(date = it) } }
        NumberField(R.string.odometer_then, form.distance, state.car.unit.symbol) { viewModel.change { copy(distance = it) } }
        OutlinedTextField(form.garage, { viewModel.change { copy(garage = it) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.out_garage)) }, singleLine = true)
        OutlinedTextField(
            form.total, { viewModel.change { copy(total = it.take(14)) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.out_total)) }, suffix = { Text(form.currency) },
            isError = form.total.isNotBlank() && OutServiceViewModel.cents(form.total) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
        )
    }
    val (services, faults, advice) = remember(form.work, form.services, form.faults, form.advice, state) { viewModel.offers(form, state) }
    if (services.isEmpty() && faults.isEmpty() && advice.isEmpty()) return
    Panel(R.string.out_follows) {
        Text(stringResource(R.string.out_follows_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        fun Set<Long>.toggled(id: Long) = if (id in this) this - id else this + id
        services.forEach { Tick(it.title, stringResource(R.string.out_follows_service), it.id in form.services) { viewModel.change { copy(services = this.services.toggled(it.id)) } } }
        faults.forEach { Tick(it.description, stringResource(R.string.out_follows_fault), it.id in form.faults) { viewModel.change { copy(faults = this.faults.toggled(it.id)) } } }
        advice.forEach { Tick(it.text, stringResource(R.string.out_follows_advice), it.id in form.advice) { viewModel.change { copy(advice = this.advice.toggled(it.id)) } } }
    }
}

@Composable
private fun Tick(title: String, from: String, on: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(from, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ItemRow(item: OutServiceItem, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val accent = item.area.accent.colors
        Box(Modifier.size(32.dp).clip(MaterialTheme.shapes.small).background(accent.container), Alignment.Center) {
            Icon(painterResource(item.kind.icon), contentDescription = null, Modifier.size(18.dp), tint = accent.ink)
        }
        Column(Modifier.weight(1f)) {
            Text(item.text)
            Text("${stringResource(item.kind.label)} · ${stringResource(item.area.label)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ItemForm(item: OutServiceItem?, onSave: (OutServiceItem) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(item?.text.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(item?.kind ?: WorkKind.REPLACED) }
    var area by rememberSaveable { mutableStateOf(item?.area ?: CarArea.ENGINE) }
    FormDialog(
        stringResource(if (item == null) R.string.out_item_add else R.string.out_item_edit), text.isNotBlank(),
        onSave = { onSave((item ?: OutServiceItem(kind = kind, area = area, text = "")).copy(kind = kind, area = area, text = text.trim())) }, onDismiss = onDismiss,
    ) {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.out_item_text)) })
        Text(stringResource(R.string.out_item_kind), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { WorkKind.entries.forEach { FilterChip(kind == it, { kind = it }, { Text(stringResource(it.label)) }) } }
        Text(stringResource(R.string.state_section), style = MaterialTheme.typography.titleSmall)
        AreaChips(area) { area = it }
    }
}

// Bills

/** Scan, photo or file. The scanner of Google straightens the pages. Phones without it use the camera app. */
@Composable
private fun AddBill(viewModel: OutServiceViewModel, enabled: Boolean) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    var noCamera by remember { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(OpenMultipleDocuments(), viewModel::add)
    val photo = rememberLauncherForActivityResult(TakePicture()) { taken -> if (taken) viewModel.add(listOf(Uri.fromFile(viewModel.photoPlace(delete = false)))) }
    val scanner = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.add(GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty().map { it.imageUri })
    }
    fun takePhoto() = try {
        noCamera = false
        photo.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", viewModel.photoPlace()))
    } catch (_: ActivityNotFoundException) {
        noCamera = true
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            {
                val options = GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(MAX_SCAN).setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
                if (activity == null) takePhoto() else GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                    .addOnSuccessListener { scanner.launch(IntentSenderRequest.Builder(it).build()) }
                    .addOnFailureListener { Log.w("OutServicesTab", "No document scanner", it); takePhoto() }
            },
            enabled = enabled,
        ) {
            Icon(painterResource(R.drawable.ic_document_scanner), contentDescription = null, Modifier.padding(end = 8.dp).size(20.dp))
            Text(stringResource(R.string.out_scan))
        }
        OutlinedButton(::takePhoto, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null, Modifier.padding(end = 8.dp).size(20.dp))
            Text(stringResource(R.string.out_photo))
        }
        OutlinedButton({ files.launch(arrayOf("application/pdf", "image/*")) }, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_attach_file), contentDescription = null, Modifier.padding(end = 8.dp).size(20.dp))
            Text(stringResource(R.string.out_file))
        }
    }
    if (noCamera) Text(stringResource(R.string.out_no_camera), color = MaterialTheme.colorScheme.error)
}

private const val MAX_SCAN = 10

@Composable
private fun Bills(viewModel: OutServiceViewModel, bills: List<BillFile>, onOpen: (BillFile) -> Unit, onRemove: ((BillFile) -> Unit)? = null) {
    if (bills.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        bills.forEachIndexed { index, bill ->
            key(bill.id) {
                val name = stringResource(R.string.out_page, index + 1)
                Box(Modifier.size(96.dp, 128.dp).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small).clickable { onOpen(bill) }) {
                    rememberPage(viewModel.pictures, viewModel.file(bill), bill.kind, page = 1, width = 300)?.let {
                        Image(it.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } ?: Text(name, Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodySmall)
                    onRemove?.let {
                        IconButton({ it(bill) }, Modifier.align(Alignment.TopEnd)) {
                            Icon(Icons.Default.Close, stringResource(R.string.out_page_remove, index + 1), Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(2.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillViewer(viewModel: OutServiceViewModel, bill: BillFile, onClose: () -> Unit) {
    val context = LocalContext.current
    val title = stringResource(R.string.out_bill)
    PageViewer(viewModel.pictures, ViewedFile(title, viewModel.file(bill), bill.kind, bill.pageCount), startPage = 1, onOpenFile = { context.openFile(viewModel.file(bill), title + if (bill.kind == DocumentKind.PDF) ".pdf" else ".jpg", bill.mimeType) }, onClose = onClose)
}

// One entry

@Composable
private fun Details(viewModel: OutServiceViewModel, entry: OutServiceWithItems, unit: DistanceUnit) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<BillFile?>(null) }
    val service = entry.service
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            TextButton({ viewModel.opened = null }) { Text(stringResource(R.string.out_all)) }
            WorkStamp(entry, unit)
            Panel(R.string.out_work) {
                if (entry.items.isEmpty()) Text(stringResource(R.string.out_work_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                entry.items.forEach { item ->
                    ItemRow(item)
                    if (item.kind == WorkKind.ADVISED) Tick(stringResource(R.string.out_settled), stringResource(R.string.out_settled_body), item.settled) { viewModel.setSettled(item, !item.settled) }
                }
            }
            if (service.described.isNotBlank()) Panel(R.string.out_described) { Text(service.described) }
            if (entry.files.isNotEmpty()) Panel(R.string.out_bill) { Bills(viewModel, entry.files, onOpen = { viewing = it }) }
            service.totalCents?.let { Text(stringResource(R.string.out_total_is, price(it, service.currency)), style = MaterialTheme.typography.titleMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ viewModel.edit(entry) }) {
                    Icon(Icons.Default.Edit, contentDescription = null, Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(R.string.out_edit))
                }
                TextButton({ deleting = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (deleting) ConfirmDelete(stringResource(R.string.out_delete_title), stringResource(R.string.out_delete_body), onConfirm = { viewModel.delete(entry) }, onDismiss = { deleting = false })
    viewing?.let { BillViewer(viewModel, it) { viewing = null } }
}
