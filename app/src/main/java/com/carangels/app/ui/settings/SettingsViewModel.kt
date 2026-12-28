package com.carangels.app.ui.settings

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.Accelerator
import com.carangels.app.ai.CatalogModel
import com.carangels.app.ai.DownloadState
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.ModelUpdate
import com.carangels.app.ai.Speed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SettingsViewModel(container: AppContainer) : ViewModel() {
    private val models = container.models
    private val settings = container.aiSettings
    private val probe = container.deviceProbe
    private val llm = container.llm
    val updates = container.updates

    val engine = llm.state
    val installed = models.models
    val downloads = models.downloads

    var device by mutableStateOf(probe.profile())
        private set
    var skipped by mutableStateOf(settings.crashed)
        private set

    /** Percent copied, or null when no import is running. */
    var importProgress by mutableStateOf<Int?>(null)
        private set
    var importError by mutableStateOf<Throwable?>(null)
        private set

    val language = container.language
    val theme = container.theme
    val store = container.store
    val billing = container.billing
    val carCount = container.garage.observeCars().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    /** Of the car that has the most, because the limit counts for each car. */
    val documentCount = container.garage.observeCars().map { cars -> cars.maxOfOrNull { it.documentCount } ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val conversationCount = container.garage.observeConversationCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    init {
        models.refresh()
    }

    fun download(model: CatalogModel, wifiOnly: Boolean) = models.download(model, updates.version(model), wifiOnly)

    /** The updates the owner has to agree to, or empty. */
    var offered by mutableStateOf(emptyList<ModelUpdate>())
        private set

    /** Looks for new versions of all models, and offers those there are. */
    fun findUpdates() {
        viewModelScope.launch {
            val busy = downloads.value.filterValues { it !is DownloadState.Failed }.keys
            offered = updates.check().orEmpty().filter { it.model.fileName !in busy }
        }
    }

    fun offer(updates: List<ModelUpdate>) {
        offered = updates
    }

    fun update(updates: List<ModelUpdate>, wifiOnly: Boolean) = updates.forEach { models.download(it.model, it.version, wifiOnly) }

    fun storage(model: File) = models.files.storage(model)

    fun checkIfOld() {
        viewModelScope.launch { updates.checkIfOld() }
    }

    fun cancelDownload(model: CatalogModel) = models.cancelDownload(model)

    /** Lets the next start use the parts of the phone again that the app avoids since a crash. */
    fun forgetCrashes() {
        settings.forgetCrashes()
        refreshPhone()
    }

    /** What earlier answers of a model measured on this phone. */
    fun speeds(model: String): Map<Accelerator, Speed> = settings.speeds(model)

    fun import(source: Uri) {
        importProgress = 0
        importError = null
        viewModelScope.launch {
            try {
                models.import(source) { importProgress = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Other apps supply this file and can fail in any way.
                importError = e
            } finally {
                importProgress = null
                refreshPhone()
            }
        }
    }

    fun load(model: File) {
        viewModelScope.launch {
            llm.load(model)
            refreshPhone()
        }
    }

    fun unload() {
        viewModelScope.launch {
            llm.unload()
            refreshPhone()
        }
    }

    fun delete(model: File) {
        viewModelScope.launch {
            if ((engine.value as? EngineState.Ready)?.model == model.name) llm.unload()
            models.delete(model)
            refreshPhone()
        }
    }

    private fun refreshPhone() {
        device = probe.profile()
        skipped = settings.crashed
    }
}
