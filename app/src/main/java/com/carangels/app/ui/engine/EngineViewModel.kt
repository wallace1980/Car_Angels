package com.carangels.app.ui.engine

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carangels.app.AppContainer
import com.carangels.app.ai.Accelerator
import com.carangels.app.ai.EngineState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

class EngineViewModel(container: AppContainer) : ViewModel() {
    private val store = container.models
    private val settings = container.aiSettings
    private val probe = container.deviceProbe
    private val llm = container.llm

    val state = llm.state
    val models = store.models

    var device by mutableStateOf(probe.profile())
        private set
    var choice by mutableStateOf(settings.choice)
        private set
    var skipped by mutableStateOf(settings.crashed)
        private set

    /** Percent copied, or null when no import is running. */
    var importProgress by mutableStateOf<Int?>(null)
        private set
    var importError by mutableStateOf<String?>(null)
        private set

    init {
        store.refresh()
    }

    fun choose(accelerator: Accelerator?) {
        settings.choice = accelerator
        choice = accelerator
    }

    fun import(source: Uri) {
        importProgress = 0
        importError = null
        viewModelScope.launch {
            try {
                store.import(source) { importProgress = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // Other apps supply this file and can fail in any way.
                importError = e.message ?: e.toString()
            } finally {
                importProgress = null
                device = probe.profile()
            }
        }
    }

    fun load(model: File) {
        viewModelScope.launch {
            llm.load(model, choice)
            refreshAfterEngineChange()
        }
    }

    fun unload() {
        viewModelScope.launch {
            llm.unload()
            refreshAfterEngineChange()
        }
    }

    fun delete(model: File) {
        viewModelScope.launch {
            if ((state.value as? EngineState.Ready)?.model == model.name) llm.unload()
            store.delete(model)
            refreshAfterEngineChange()
        }
    }

    private fun refreshAfterEngineChange() {
        device = probe.profile()
        skipped = settings.crashed
    }
}
